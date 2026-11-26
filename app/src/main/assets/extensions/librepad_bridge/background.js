"use strict";

// Background port to LibrePad native runtime for extension-level diagnostics and lifecycle status.
let runtimePort = null;

function connectRuntime() {
  try {
    runtimePort = browser.runtime.connectNative("librepad_bridge_bg");
    runtimePort.postMessage({
      type: "BG_BRIDGE_ONLINE",
      version: "1.0.0"
    });
    runtimePort.onDisconnect.addListener(() => {
      runtimePort = null;
    });
  } catch (err) {
    console.warn("[LibrePad Bridge] Background native connect error:", err);
  }
}

connectRuntime();
