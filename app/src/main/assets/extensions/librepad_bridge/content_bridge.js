(function () {
  "use strict";

  // Bind strictly to top-level document frame so subframes never hijack the tab's native port.
  if (window.top !== window.self) {
    return;
  }

  let port = null;
  let selectionTimer = null;

  const IGNORED_TAGS = new Set([
    "SCRIPT", "STYLE", "NOSCRIPT", "SVG", "CANVAS", "IFRAME",
    "NAV", "FOOTER", "HEADER", "ASIDE", "FORM", "BUTTON"
  ]);

  function getMetaDescription() {
    const meta =
      document.querySelector('meta[name="description"]') ||
      document.querySelector('meta[property="og:description"]');
    return meta ? (meta.getAttribute("content") || "").trim() : "";
  }

  function extractReadableText() {
    const root =
      document.querySelector("article") ||
      document.querySelector("main") ||
      document.querySelector('[role="main"]') ||
      document.body;

    if (!root) {
      return "";
    }

    const walker = document.createTreeWalker(
      root,
      NodeFilter.SHOW_TEXT,
      {
        acceptNode(node) {
          const parent = node.parentElement;
          if (!parent) return NodeFilter.FILTER_REJECT;
          let cur = parent;
          while (cur && cur !== root) {
            if (IGNORED_TAGS.has(cur.tagName)) {
              return NodeFilter.FILTER_REJECT;
            }
            if (cur.getAttribute && cur.getAttribute("aria-hidden") === "true") {
              return NodeFilter.FILTER_REJECT;
            }
            cur = cur.parentElement;
          }
          const txt = (node.nodeValue || "").replace(/\s+/g, " ").trim();
          return txt.length > 1 ? NodeFilter.FILTER_ACCEPT : NodeFilter.FILTER_REJECT;
        }
      }
    );

    const chunks = [];
    let totalLen = 0;
    const MAX_CHARS = 18000;

    while (walker.nextNode() && totalLen < MAX_CHARS) {
      const piece = walker.currentNode.nodeValue.replace(/\s+/g, " ").trim();
      if (piece) {
        chunks.push(piece);
        totalLen += piece.length + 1;
      }
    }

    let joined = chunks.join(" ");
    if (joined.length > MAX_CHARS) {
      joined = joined.slice(0, MAX_CHARS) + "…";
    }
    return joined;
  }

  function extractHeadings() {
    const nodes = document.querySelectorAll("h1, h2, h3");
    const headings = [];
    for (let i = 0; i < nodes.length && headings.length < 18; i++) {
      const text = (nodes[i].innerText || nodes[i].textContent || "").replace(/\s+/g, " ").trim();
      if (text.length > 2 && text.length < 180) {
        headings.push(nodes[i].tagName + ": " + text);
      }
    }
    return headings;
  }

  function collectPageContext(requestId) {
    const selection = (window.getSelection ? window.getSelection().toString() : "").trim();
    const content = extractReadableText();
    const words = content ? content.split(/\s+/).filter(Boolean).length : 0;

    return {
      type: "PAGE_CONTEXT",
      requestId: requestId || "",
      title: (document.title || "").trim(),
      url: window.location.href,
      description: getMetaDescription(),
      selection: selection.slice(0, 8000),
      headings: extractHeadings(),
      content: content,
      wordCount: words,
      lang: document.documentElement.lang || navigator.language || "pt-BR",
      isGeminiWeb: window.location.hostname === "gemini.google.com"
    };
  }

  function findGeminiEditor() {
    const selectors = [
      'rich-textarea div.ql-editor[contenteditable="true"]',
      'div.ql-editor[contenteditable="true"]',
      'div[role="textbox"][contenteditable="true"]',
      'div[contenteditable="true"][aria-label]',
      'textarea'
    ];
    for (const sel of selectors) {
      const el = document.querySelector(sel);
      if (el && el.offsetParent !== null) {
        return el;
      }
    }
    return null;
  }

  function findGeminiSendButton() {
    const selectors = [
      'button.send-button:not([disabled])',
      'button[aria-label*="Send"]:not([disabled])',
      'button[aria-label*="Enviar"]:not([disabled])',
      'button[mattooltip*="Send"]:not([disabled])',
      'button[mattooltip*="Enviar"]:not([disabled])'
    ];
    for (const sel of selectors) {
      const btn = document.querySelector(sel);
      if (btn && btn.offsetParent !== null) {
        return btn;
      }
    }
    return null;
  }

  function injectPromptIntoGemini(promptText, autoSubmit) {
    const editor = findGeminiEditor();
    if (!editor) {
      return {
        type: "GEMINI_INJECT_RESULT",
        ok: false,
        submitted: false,
        reason: "EDITOR_NOT_FOUND"
      };
    }

    editor.focus();

    if (editor.tagName === "TEXTAREA" || editor.tagName === "INPUT") {
      const proto = Object.getPrototypeOf(editor);
      const setter = Object.getOwnPropertyDescriptor(proto, "value")?.set;
      if (setter) {
        setter.call(editor, promptText);
      } else {
        editor.value = promptText;
      }
      editor.dispatchEvent(new Event("input", { bubbles: true }));
      editor.dispatchEvent(new Event("change", { bubbles: true }));
    } else {
      // Rich contenteditable (Quill / Angular / Wiz editor used by gemini.google.com)
      try {
        document.execCommand("selectAll", false, null);
        const inserted = document.execCommand("insertText", false, promptText);
        if (!inserted) {
          throw new Error("execCommand returned false");
        }
      } catch (_) {
        editor.innerHTML = "";
        const lines = promptText.split("\n");
        for (const line of lines) {
          const p = document.createElement("p");
          p.textContent = line || "\u200B";
          editor.appendChild(p);
        }
        editor.classList.remove("ql-blank");
        editor.dispatchEvent(
          new InputEvent("input", {
            bubbles: true,
            cancelable: true,
            inputType: "insertText",
            data: promptText
          })
        );
      }
    }

    if (autoSubmit) {
      setTimeout(() => {
        const sendBtn = findGeminiSendButton();
        if (sendBtn) {
          sendBtn.click();
        }
      }, 220);
    }

    return {
      type: "GEMINI_INJECT_RESULT",
      ok: true,
      submitted: Boolean(autoSubmit)
    };
  }

  function connectSessionBridge() {
    try {
      port = browser.runtime.connectNative("librepad_bridge");

      port.onMessage.addListener((message) => {
        if (!message || !message.action) return;

        if (message.action === "EXTRACT_PAGE_CONTEXT") {
          port.postMessage(collectPageContext(message.requestId));
        } else if (message.action === "INJECT_GEMINI_PROMPT") {
          const result = injectPromptIntoGemini(message.prompt || "", Boolean(message.autoSubmit));
          port.postMessage(result);
        }
      });

      port.onDisconnect.addListener(() => {
        port = null;
      });

      port.postMessage({
        type: "BRIDGE_READY",
        url: window.location.href,
        title: document.title || "",
        isGeminiWeb: window.location.hostname === "gemini.google.com"
      });

      // Push initial lightweight context snapshot after page load
      setTimeout(() => {
        if (port) {
          port.postMessage(collectPageContext("initial"));
        }
      }, 600);

      scheduleDuckDuckGoExtraction();
      setupGoogleAiStudioTokenWatcher();
    } catch (err) {
      console.warn("[LibrePad Bridge] Session native connect failed:", err);
    }
  }

  let lastCapturedGoogleToken = "";

  function setupGoogleAiStudioTokenWatcher() {
    const host = window.location.hostname.toLowerCase();
    if (host !== "aistudio.google.com") return;

    const TOKEN_REGEX = /\b(AIza[0-9A-Za-z_-]{35})\b/;

    function tryCaptureFromText(text) {
      if (!port || !text) return;
      const match = String(text).match(TOKEN_REGEX);
      if (match && match[1] && match[1] !== lastCapturedGoogleToken) {
        lastCapturedGoogleToken = match[1];
        port.postMessage({
          type: "GOOGLE_TOKEN_CAPTURED",
          token: match[1]
        });
      }
    }

    // Capture immediately if a full key is displayed in a dialog/table
    const observer = new MutationObserver(() => {
      const dialog = document.querySelector('[role="dialog"], mat-dialog-container, .cdk-overlay-pane');
      if (dialog) {
        tryCaptureFromText(dialog.innerText || dialog.textContent);
      }
    });
    if (document.body) {
      observer.observe(document.body, { childList: true, subtree: true });
    }

    // Capture when user clicks Copy inside Google AI Studio
    document.addEventListener("copy", () => {
      setTimeout(() => {
        const sel = window.getSelection ? window.getSelection().toString() : "";
        tryCaptureFromText(sel);
        if (navigator.clipboard && navigator.clipboard.readText) {
          navigator.clipboard.readText().then(tryCaptureFromText).catch(() => {});
        }
      }, 60);
    });
  }

  let lastDdgQueryKey = "";

  function isDuckDuckGoSearchPage() {
    const host = window.location.hostname.toLowerCase();
    if (!host.endsWith("duckduckgo.com")) return false;
    const params = new URLSearchParams(window.location.search);
    return Boolean((params.get("q") || "").trim());
  }

  function extractDuckDuckGoResults() {
    const params = new URLSearchParams(window.location.search);
    const query = (params.get("q") || "").trim();
    if (!query) return null;

    const containers = document.querySelectorAll(
      '[data-testid="result"], .react-results--main article, .results .result'
    );
    const items = [];
    const seen = new Set();

    for (let i = 0; i < containers.length && items.length < 6; i++) {
      const card = containers[i];
      const titleNode = card.querySelector('h2 a, [data-testid="result-title-a"], .result__a');
      const snippetNode = card.querySelector(
        '[data-result="snippet"], [data-testid="result-snippet"], .result__snippet'
      );
      const title = (titleNode ? titleNode.textContent : "").replace(/\s+/g, " ").trim().slice(0, 95);
      const snippet = (snippetNode ? snippetNode.textContent : "").replace(/\s+/g, " ").trim().slice(0, 175);
      if (title && snippet && !seen.has(title)) {
        seen.add(title);
        items.push({ title, snippet });
      }
    }

    if (items.length === 0) return null;
    return { query, url: window.location.href, results: items };
  }

  function scheduleDuckDuckGoExtraction(attempt = 0) {
    if (!port || !isDuckDuckGoSearchPage()) return;
    const currentKey = window.location.href;
    if (currentKey === lastDdgQueryKey) return;

    const payload = extractDuckDuckGoResults();
    if (payload && payload.results.length >= 2) {
      lastDdgQueryKey = currentKey;
      port.postMessage({
        type: "DDG_SEARCH_RESULTS",
        query: payload.query,
        url: payload.url,
        results: payload.results
      });
      return;
    }

    if (attempt < 12) {
      setTimeout(() => scheduleDuckDuckGoExtraction(attempt + 1), 280);
    } else if (payload) {
      lastDdgQueryKey = currentKey;
      port.postMessage({
        type: "DDG_SEARCH_RESULTS",
        query: payload.query,
        url: payload.url,
        results: payload.results
      });
    }
  }

  // Watch SPA URL changes on DuckDuckGo (pushState / popstate)
  let lastObservedHref = window.location.href;
  setInterval(() => {
    if (window.location.href !== lastObservedHref) {
      lastObservedHref = window.location.href;
      scheduleDuckDuckGoExtraction(0);
    }
  }, 600);

  document.addEventListener("selectionchange", () => {
    if (!port) return;
    if (selectionTimer) clearTimeout(selectionTimer);
    selectionTimer = setTimeout(() => {
      if (!port) return;
      const sel = (window.getSelection ? window.getSelection().toString() : "").trim();
      port.postMessage({
        type: "SELECTION_CHANGED",
        selection: sel.slice(0, 8000),
        url: window.location.href
      });
    }, 260);
  });

  connectSessionBridge();
})();
