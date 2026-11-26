# 🐺✨ LibrePad AI Browser

Navegador nativo para **Android & Tablets** construído sobre o motor real **Mozilla GeckoView 138** (mesmo motor do Firefox/LibreWolf), combinando **arquitetura de privacidade LibreWolf**, **suporte real a WebExtensions (com uBlock Origin pré-instalado)**, **login Google persistente com Gemini** e **interface nativa Split-View para Tablets e IA híbrida**.

---

## 🏗️ Arquitetura Principal

1. **Baseado na Arquitetura LibreWolf (`LibreWolfConfigGenerator.kt` + `GeckoRuntimeSettings`)**
   - Gera dinamicamente o arquivo nativo `librewolf-geckoview-config.yaml` carregado na inicialização do motor Gecko.
   - **0% Telemetria**: Desativa integralmente `toolkit.telemetry.*`, `datareporting.*`, estudos `Normandy/Shield`, pings de portal cativo e conexões especulativas (`prefetch` / `predictor`).
   - **DNS-over-HTTPS (DoH / TRR) Nativo**: Pré-configurado com **Quad9** (`https://dns.quad9.net/dns-query`), alternável em tempo real para **Mullvad DNS (Adblock)**, **Cloudflare**, **AdGuard** ou endpoint RFC 8484 personalizado (em modo Padrão ou Estrito).
   - **Limpeza de URLs & Anti-Rastreamento Estrito**: Remove automaticamente `utm_*`, `fbclid`, `gclid`, `mc_eid` (preservando parâmetros OAuth!), envia `Sec-GPC: 1`, ativa Fission (isolamento de processos por site) e libera `about:config` diretamente na barra de endereços.

2. **Sessões Salvas + Compatibilidade Total com Login Google & Gemini**
   - Mantém sessões e cookies primários persistentes ao fechar o navegador (`privacy.clearOnShutdown.cookies = false`), enquanto isola rastreadores entre sites via **Total Cookie Protection (dFPI — `cookieBehavior = 5`)**.
   - Aplica **Fingerprinting Protection (FPP)** moderno em vez do RFP legado destrutivo por padrão, mantendo WebGL, Passkeys/WebAuthn (`FIDO2`) e popups OAuth (`window.opener` via `onNewSession`) 100% funcionais em `accounts.google.com` e `gemini.google.com`.

3. **Sistema Completo de Extensões (`WebExtensionController`)**
   - **uBlock Origin Pré-Instalado Offline**: Inclui o pacote oficial assinado pela Mozilla (`assets/extensions/ublock_origin.xpi`) instalado automaticamente no primeiro uso e habilitado também em Abas Privadas.
   - **Loja Oficial Mozilla Add-ons (AMO) & `.xpi`**: Suporte a `mozAddonManager` para instalar extensões diretamente de `addons.mozilla.org`, catálogo curado de 1 toque (Dark Reader, Bitwarden, Privacy Badger, Consent-O-Matic, Decentraleyes, SponsorBlock, Violentmonkey) e instalação de arquivos `.xpi` locais.
   - **Popups de Extensão em Tablets**: Tocar no ícone do uBlock Origin (ou outra extensão) na barra de ferramentas abre o popup interativo real da extensão em um card flutuante.

4. **Painel Lateral (Split-View) Híbrido de IA & Gemini**
   - **Modo 1 — Gemini Web Oficial (`gemini.google.com/app`)**: Sessão Gecko dedicada lado a lado compartilhando o login Google persistente do navegador, com barra de ponte contextual (*Enviar Aba*, *Resumir no Gemini*, *Enviar Seleção*, *Traduzir PT-BR*) alimentada pela WebExtension interna `bridge@librepad.browser`. Suporta upload de imagens/PDFs e microfone.
   - **Modo 2 — Assistente Contextual Nativo**: Chat nativo em Material 3 lendo o conteúdo limpo da aba aberta via:
     - **Google Gemini REST API** (`gemini-2.5-flash` / `gemini-2.5-pro`)
     - **IA Local Privada via Ollama** (`http://127.0.0.1:11434` ou servidor na LAN)
     - **Endpoints Compatíveis com OpenAI** (`LM Studio`, `llama.cpp`, `vLLM`)
     - **Extrator Local Offline (TF-IDF)** sem necessidade de rede ou chave de API.

5. **Ergonomia Nativa para Tablets, Stylus e Capas Teclado**
   - Barra horizontal de abas estilo desktop em telas `>= 600dp`, divisor Split-View arrastável (`28%`–`62%`), suporte a Samsung DeX / Multi-Janela redimensionável e botão flutuante instantâneo ao selecionar texto com caneta stylus ou toque.
   - **Atalhos de Teclado Físico**:
     - `Ctrl + T`: Nova aba
     - `Ctrl + Shift + P`: Nova aba privada
     - `Ctrl + W`: Fechar aba atual
     - `Ctrl + L`: Focar barra de endereços (Omnibox)
     - `Ctrl + R` / `F5`: Recarregar página
     - `Ctrl + F`: Localizar na página
     - `Ctrl + G`: Abrir/fechar Split-View Gemini & IA
     - `Ctrl + Tab`: Alternar entre abas abertas

---

## 🚀 Como Compilar e Instalar

```bash
# Executar suíte de testes unitários
./gradlew testDebugUnitTest

# Gerar APKs instaláveis (ARM64 para tablets/celulares, x86_64 e Universal)
./gradlew assembleRelease
```

Os APKs gerados ficam em `app/build/outputs/apk/release/`:
- `app-arm64-v8a-release.apk` — Recomendado para tablets e smartphones Android modernos (ARM64).
- `app-x86_64-release.apk` — Para Chromebooks Intel/AMD, tablets x86_64 e emuladores.
- `app-universal-release.apk` — Pacote universal compatível com todas as arquiteturas.
