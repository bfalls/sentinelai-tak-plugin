<p align="center">
  <img src="docs/sentinelai-banner.png" alt="SentinelAI for CivTAK" width="100%">
</p>

# SentinelAI for CivTAK

**AI-powered mission analysis, embedded directly in CivTAK.**

SentinelAI is an Android plugin for CivTAK that delivers fast, structured, AI-assisted mission analysis inside the TAK environment. It enables operators and analysts to ask natural-language questions about an operational context and receive concise summaries, risks, and actionable recommendations — without leaving CivTAK.

---

## Why SentinelAI

Modern missions generate more data than a human can synthesize in real time. SentinelAI acts as an analysis copilot, turning mission context into clarity.

- Reduce cognitive load during operations
- Surface risks early
- Provide structured, explainable outputs
- Keep sensitive workflows off the device and under your control

---

## Key Capabilities

- **Mission Analysis Panel**
  - Ask free-form questions about a mission
  - Chat-style history of analysis requests and responses

- **Context-Aware Requests**
  - Time window selection
  - Location and signal context
  - Mission notes and metadata

- **Clear Outputs**
  - Intent classification
  - Executive summary
  - Risk list
  - Actionable recommendations

- **Secure by Design**
  - No AI models or credentials embedded in the APK
  - Plugin communicates only with a backend service you control
  - Suitable for on-prem or controlled cloud deployments

---

## Architecture Overview

```
CivTAK (Android Plugin)
        |
        | HTTPS (JSON)
        v
SentinelAI Backend (FastAPI)
        |
        | AI / Analysis Engine
        v
Structured Mission Intelligence
```

- **Android plugin**: UI, configuration, context collection
- **Backend service**: AI orchestration, policy enforcement, model integration

---

## Development & Testing

### Standalone App Mode
The plugin can run as a standard Android app for development and testing.

- Works on Android emulators
- No CivTAK installation required (may not be supported anyway)
- Ideal for UI, networking, and backend validation

### CivTAK Plugin Mode

Use the ATAK-CIV developer APK from the same SDK as the plug-in build. For the
official 5.9 SDK, extract its `main.jar` outside the repository and build with:

```powershell
.\gradlew.bat :app:assembleDebug "-Patak59SdkJar=C:\path\to\ATAK-CIV-5.9.0.4-SDK\main.jar"
```

The build without the property uses the bundled 5.6 API JAR. Install the debug
APK and enable SentinelAI in ATAK's plug-in manager. Tap a map marker, then open
SentinelAI from ATAK's tools. The analysis form shows the selected marker, and
can include it with the live map extent and ownship position in the request.

Connect ATAK to TAK Server over TLS, then tap **Select Data Sync mission** in
SentinelAI. Choose a mission and turn on **Include mission notes** to send
its description and log entries with the analysis request.

For a manual check, use a test mission and a local request receiver. Enable
**Include map extent** and verify that the JSON contains the mission GUID, the
expected notes, map bounds, and ATAK's ownship position if a fix is available.
Turn off **Include mission notes** and verify that the next request omits notes.

---

## Installation
### Download
On your mobile device, browse to the Releases section of this repo.
Find the release and tap on the debug or release link in the Assets section.

Download latest here: [![Download APK](https://img.shields.io/github/v/release/bfalls/sentinelai-tak-plugin?label=Download%20APK)](https://github.com/bfalls/sentinelai-tak-plugin/releases/latest)

### Install
On Android (do one of the following)
- Tap the download notification
- Open Files / My Files → Downloads
- Tap the APK from the browser’s download list

## Configuration

All configuration is managed locally on the device via the SentinelAI Settings screen:

- Backend URL
- API key
- Request timeout
- Debug logging toggle

No configuration is hard-coded into the application.

---

## Security Model

- No direct LLM access from the device
- All requests are routed through a backend you own
- No sensitive mission data is persisted by default
- Designed to support air-gapped or restricted environments

---

## Technology Stack

### Android Plugin
- Kotlin
- AndroidX
- OkHttp
- Coroutines
- Moshi / Gson

### Backend
- Python
- FastAPI
- Pydantic
- Provider-agnostic AI integration

---

## Status

SentinelAI is currently in **active development** and suitable for:

- Technical demos
- Internal evaluations
- Controlled pilot deployments

---

## Download

The latest builds are published on the [GitHub Releases page](../../releases/latest).

- **Release APK**: Recommended for evaluations and general testing (unsigned if no signing keys are configured).
- **Debug APK**: Provided for development and troubleshooting.

---

## License

Apache License 2.0

Licensed under the Apache License, Version 2.0. See [LICENSE](LICENSE) for details.

---

## Contact

For demos, integration discussions, or questions, contact:

**SentinelAI Team**
