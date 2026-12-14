<div align="center">

# ZenRoute

**A native Android OpenAI-compatible AI router with automatic `429` failover, hardware-backed key storage, and an expressive AMOLED interface.**

[![Android](https://img.shields.io/badge/Android-8.0%2B%20(API%2026)-3DDC84?style=flat-square&logo=android&logoColor=white)](https://developer.android.com)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.0.21-7F52FF?style=flat-square&logo=kotlin&logoColor=white)](https://kotlinlang.org)
[![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203%20Expressive-4285F4?style=flat-square&logo=jetpackcompose&logoColor=white)](https://developer.android.com/jetpack/compose)
[![License: MIT](https://img.shields.io/badge/License-MIT-7CFFCB?style=flat-square)](LICENSE)

</div>

---

## Overview

**ZenRoute** turns your Android phone into a lightweight, zero-bloat local AI gateway. Plug in your own free-tier API keys from multiple LLM providers, and ZenRoute exposes a single local `/v1` OpenAI-compatible endpoint (`http://127.0.0.1:8080/v1`)—or shares it securely over your Wi-Fi hotspot to your laptop.

Whenever a provider hits its rate limit (`HTTP 429`), times out, or returns a server error, ZenRoute parses the provider's reset headers, places that key into a live cooldown, and silently fails over to your starred favorites and next healthy provider.

---

## Key Features

### Smart Routing & Failover Core
* **Unified Local `/v1` Proxy:** Pure Kotlin Coroutines `ServerSocket` supporting `/health`, `/v1/models`, and `/v1/chat/completions` with full Server-Sent Events (SSE) streaming, `Transfer-Encoding: chunked`, and multimodal vision payloads.
* **Header-Aware `429` Failover:** Reads `Retry-After` and `x-ratelimit-reset-*` headers to track exact cooldown windows and automatically recover keys the moment they reset.
* **Manual Selection + Starred Failover Pool:** Pick any connected provider and live-synced model (`provider/model` or `auto`), star up to 2 favorites per provider for priority failover, and block unwanted models.
* **Strict Privacy Mode:** One-tap filter that restricts routing strictly to privacy-safe / non-training endpoints.

### Android-Native Superpowers
* **Quick Settings Tile:** Start or stop the local proxy straight from your Android notification shade.
* **Pocket LAN / Hotspot Gateway:** Bind to `0.0.0.0:8080` with an auto-generated Bearer token (`zr_...`) and scannable QR code so laptops running VS Code, Cline, Aider, or Continue can route through your phone.
* **Highlight-Anywhere AI (`Ask ZenRoute AI`):** Select text in any browser, PDF, messaging app, or editor to summarize, fix grammar, explain, translate, copy, or replace in-place inside a floating AMOLED sheet.
* **Built-In Chat Playground:** Multi-turn streaming chat with latency inspection, reasoning separation, persistent file context (code, Office XML, ZIPs, images), per-session async history, and direct `.md`/`.txt`/`.zip` exports.
* **Authenticated Automation Bridge:** Passive `BroadcastReceiver` (`com.zenroute.router.ACTION_PROMPT`) secured with your local `zr_...` token and package-scoped replies (`reply_package`) for MacroDroid, Tasker, or Termux—requires no external apps to run.

### Flagship UI & Motion Engineering
* **True-Black AMOLED + Restrained Liquid Glass:** `#000000` canvas with elevated tonal surfaces, `1dp` top-edge specular hairlines, and concentric corner geometry (`outerRadius = innerRadius + padding`).
* **Automatic Hardware Tiering:** Detects device RAM and API level on launch (`ULTRA`, `BALANCED`, `LITE`) to enable lightweight **AGSL GPU shaders** on Android 13+ flagships while staying 60–120fps on budget phones—with zero idle animation wakeups and zero complex graphics settings.
* **Spring Physics & Tabular Metrics:** Interruptible press-in scaling (`0.96f`), GPU-accelerated spring-gliding navigation dock, synced micro-haptics, and `tnum` monospace counters that stay rock-steady during live updates.

### Local-First Security
* **Hardware-Backed KeyVault:** API keys are encrypted at rest using Android Keystore (`AES/GCM/NoPadding`) with constant-time token verification.
* **Hardened Local Gateway:** All `/v1/*` routes enforce Bearer token authentication (both loopback and LAN) with strict non-wildcard CORS to block cross-site browser access.
* **Encrypted Backup & Restore:** Export or import your entire provider vault as a passphrase-protected PBKDF2 + AES-GCM JSON file.

---

## Supported Providers

ZenRoute includes built-in adapters for 13 major free-tier providers and supports unlimited custom OpenAI-compatible endpoints:

| Provider | Protocol | Free-Tier & Routing Highlights |
|---|---|---|
| **Groq** | OpenAI-Compatible | Ultra-low latency LPU inference (Llama, Qwen) |
| **OpenRouter Free** | OpenAI-Compatible | Auto-filtered `:free` community model pool |
| **Google Gemini** | Native REST → OpenAI JSON/SSE | Long-context Gemini Flash & Pro (`x-goog-api-key`) |
| **NVIDIA NIM** | OpenAI-Compatible | Free DeepSeek, Llama & Nemotron endpoints |
| **Cloudflare Workers AI** | Workers AI OpenAI API | 10,000 free Neurons/day |
| **Z.ai (GLM)** | OpenAI-Compatible | Free GLM Flash & coding models |
| **Cerebras** | OpenAI-Compatible | High-speed wafer-scale inference |
| **Mistral AI** | OpenAI-Compatible | Mistral Small, Nemo & Codestral |
| **SambaNova** | OpenAI-Compatible | Fast Llama & DeepSeek inference |
| **GitHub Models** | OpenAI-Compatible | Free GPT-4o, DeepSeek & Phi via PAT |
| **Hugging Face Router** | OpenAI-Compatible | Unified open-weights router |
| **Cohere** | OpenAI-Compatible | Command A & Command R trial key |
| **Chutes AI** | OpenAI-Compatible | DeepSeek V3/R1 & open models |
| **Custom Endpoints** | OpenAI-Compatible | Ollama, LM Studio, or any custom `/v1` server |

---

## Getting Started

### 1. Build & Download via GitHub Actions
1. Fork or upload this repository to GitHub.
2. Open the **Actions** tab and run **Build ZenRoute APK** (or push to `main`).
3. Download the **ZenRoute-APKs** artifact and install `ZenRoute-release-signed.apk` on your Android device (Android 8.0 / API 26+).

### 2. First-Launch Setup
1. Complete the 3-step onboarding (**Local Workspace → Calm Permissions Setup → Interactive Spotlight Tour**).
2. Open the **Keys** tab and add at least 2 free API keys (e.g., Groq + Gemini).
3. Tap the **Power Orb** on the **Router** tab (or tap the **ZenRoute** Quick Settings tile) to start the router.

---

## Usage Examples

### cURL (Local or LAN)
```bash
curl http://127.0.0.1:8080/v1/chat/completions \
  -H "Content-Type: application/json" \
  -H "Authorization: Bearer zr_your_local_token" \
  -d '{
    "model": "auto",
    "messages": [{"role": "user", "content": "Explain Android AGSL shaders in one sentence."}],
    "stream": false
  }'
```

### Coding Agents (Cline, Aider, Continue, OpenCode)
* **Base URL:** `http://<phone-lan-ip>:8080/v1` (enable **Pocket LAN Mode** in the **Link** tab)
* **API Key:** Copy your `zr_...` token from the **Link** tab
* **Model:** `auto` or `<provider_id>/<model_id>` (e.g. `groq/llama-3.3-70b-versatile`)

---

## Tech Stack

* **Language:** Kotlin 2.0 (Coroutines, Flow)
* **UI & Motion:** Jetpack Compose (Material 3), Custom `Canvas` drawables, Spring Physics
* **GPU Effects:** AGSL (`RuntimeShader` on Android 13+) with automatic fallback
* **Networking:** Lightweight `java.net.ServerSocket` + `HttpURLConnection` (zero heavy server frameworks)
* **QR Generation:** ZXing Core
* **Build & CI:** Gradle 8.10.2, AGP 8.7.3, R8 Minification, GitHub Actions

---

## Disclaimer

ZenRoute is a local-first routing tool designed for personal experimentation and development. It does not generate or provide free API credits; you must supply your own API keys and abide by each upstream provider's Terms of Service and rate limits.

## License

This project is licensed under the **MIT License** — see the [LICENSE](LICENSE) file for details.
