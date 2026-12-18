# Android port: desktop feature inventory and implementation boundary

This repository is being developed as a **native Android port**, not as a browser shortcut or a mock chat screen. The Android interface is planned in Kotlin/Jetpack Compose and stays in landscape for the desktop-style workspace.

## What the original installers actually contain

The inspected macOS package is Gemini **1.159.4.1815** (com.google.GeminiMacOS). Its main executable is a compiled **arm64 Mach-O** application. The binary links to SwiftUI/AppKit and native macOS frameworks including WebKit, EventKit, ScreenCaptureKit, PhotosUI, Vision and AppIntents. Its strings also reveal a React/JavaScript surface communicating with the native host through WebKit message handlers.

The macOS bundle contains native helper processes, including an agent helper and MCP servers for Apple apps, Autodesk and Blender. The app declares permission descriptions for microphone, camera, location, calendar, reminders, Desktop/Documents/Downloads folders and Apple Events. Those are evidence of the desktop capabilities to map; they are not portable Android source code.

The two Windows EXE files are **Google Updater installers**, version **157.0.8089.0**. Their nested updater.7z payload contains updater.exe and uninstall metadata, not the installed Gemini desktop client. Their WebView2 strings belong to the updater UI and must not be mistaken for the Gemini client implementation.

The installers do not include the original source project. The Android implementation therefore has to be a clean native reimplementation based on observable product behavior and documented public interfaces. It must not copy private Google endpoints or pretend that a compiled macOS binary can be converted into an Android APK.

## Desktop behaviors to map to Android

| Desktop behavior / subsystem | Native Android counterpart | Important boundary |
|---|---|---|
| Desktop-style conversation workspace, navigation, tabs, model picker, attachments | Compose desktop workspace, touch-sized controls, multi-pane navigation, local conversation store | Entire interface is Android-native; no WebView dependency |
| Quick chat / shortcut | Android app shortcut, Quick Settings tile; optional floating overlay only after explicit overlay permission | Android does not provide unrestricted global hotkeys like desktop OSes |
| Voice input and dictation | Android SpeechRecognizer / voice input, microphone permission, editable insertion into composer | Dictation into other apps is restricted by Android's app sandbox |
| Attach files and connect folders | Storage Access Framework, persisted URI access, indexed user-selected folders (up to 100 files total across granted folders) | Only folders explicitly granted by the user are accessible |
| Screen/window sharing for context | One-shot MediaProjection capture, Android system consent dialog, foreground service | Continuous screen streaming is not implemented; Android requires consent for every projection session |
| Camera and image understanding | CameraX / Photo Picker plus Gemini multimodal request | Camera/media permission is requested only when used |
| Task / agent mode | Native task runner with explicit tool registry, task status, cancellation, approval gates and files the user selected | Android app actions are limited to this app and user-granted provider APIs |
| Gmail, Drive, Calendar and document workflows | Google OAuth consent plus public Gmail/Drive/Calendar APIs and file-provider APIs | A Gemini API key or Google One AI plan is not a substitute for OAuth scopes |
| macOS app automation / Apple Events / Finder integrations | Android intents, document providers, share sheets and explicit app integrations | Android cannot reproduce Apple Events or arbitrary cross-app control |
| Antigravity / MCP-style tools | Sandboxed Android tool adapters and optional remote MCP connections with user confirmation | Tools must be separately implemented, reviewed and permission-gated |

## Authentication and model access

The Android client sends model-list, generation, and streaming requests **directly to Google's official `generativelanguage.googleapis.com` API** over HTTPS. It does not route prompts through a third-party proxy, a Vercel function, or a project-owned server. The API key is stored locally using Android Keystore-backed encryption and sent only to that Google API host.

This is separate from signing in to a consumer Google Account. Gmail, Drive, and Calendar access must use Google's OAuth authorization flow and each product's official API; Gemini API access does not silently grant those Workspace permissions or transfer a Google One AI subscription.

The current proof-of-build uses the public Gemini Developer API. This is not the same identity/session system as the consumer Gemini desktop application, and it does not automatically inherit a Google One AI subscription. A real account-based implementation must use supported Google sign-in/OAuth flows and public APIs with explicit user consent. No private web-session scraping or undocumented endpoints will be used.

## Release gate

A buildable APK is not by itself feature parity. Do not mark this project complete or publish it as a finished port until the following have been implemented and tested on Android:

- desktop-inspired landscape workspace with usable touch targets and all visible controls connected to real actions;
- persistent conversations, model selection and attachment handling;
- secure credential storage and supported Google authentication path;
- voice input, file/folder permissions and screen-sharing consent flow;
- task execution with visible progress, stop/cancel and confirmation before external actions;
- accessibility, keyboard/IME behavior, rotation handling, low-memory recovery and offline/error states;
- automated build plus install/smoke tests on an Android emulator/device.

## Toolchain

The repository currently targets Android API 37.0 (platforms;android-37.0), JDK 27 and Gradle 9.9.3 with Android Gradle Plugin 9.6.0. The SDK platform package uses the 37.0 suffix; requesting the obsolete package id platforms;android-37 causes SDK installation to fail.