# Gemini Desktop Mobile para Android

Aplicativo Android nativo em Kotlin + Jetpack Compose, com orientação paisagem e interface desktop adaptada a toque.

## Requisitos de build
- Android SDK 37 / Android 17
- JDK 27
- Gradle 9.9.3
- Android Gradle Plugin 9.6.0

## Compilar
Execute `gradle assembleDebug assembleRelease`. O APK de debug fica em `app/build/outputs/apk/debug/`.

## Usar
Abra o aplicativo, entre em Configurações e informe sua chave da Gemini Developer API criada no Google AI Studio. A chave é guardada localmente no dispositivo. O app usa a API oficial Gemini Developer API; não herda automaticamente login ou assinatura do Gemini Desktop.

## GitHub Actions
A workflow **Build Gemini Desktop Mobile APK** executa ao enviar alterações para `main` ou manualmente pela aba Actions. Os APKs são publicados como artefato da execução.
