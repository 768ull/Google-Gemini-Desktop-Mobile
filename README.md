# Gemini Desktop Mobile — Android

[![Versões Android](https://img.shields.io/badge/Vers%C3%B5es-APK%20Android-4285F4?logo=android&logoColor=white)](https://github.com/768ull/Google-Gemini-Desktop-Mobile/releases)
[![Arquivos originais para análise](https://img.shields.io/badge/Arquivos-originais%20para%20an%C3%A1lise-6B7280)](https://github.com/768ull/Google-Gemini-Desktop-Mobile/releases/tag/Gemini)

**APK Android:** [Abrir versões e baixar o APK mais recente](https://github.com/768ull/Google-Gemini-Desktop-Mobile/releases) · **[Todas as versões](https://github.com/768ull/Google-Gemini-Desktop-Mobile/releases)**

> Os APKs são publicados na versão Android separada. Os instaladores Windows/macOS fornecidos para análise permanecem na versão Gemini e não são misturados com os downloads Android.


Este repositório contém uma implementação **Android nativa** em Kotlin + Jetpack Compose. A interface é travada em paisagem, ocupa a tela inteira e foi desenhada como um espaço de trabalho de desktop com controles de toque. Não há WebView no app Android.

## Estado da implementação

### Já implementado na base Android atual
- Área de trabalho em paisagem, tela imersiva e navegação lateral.
- Conversas locais persistidas entre sessões e lista de conversas recentes.
- Lista de modelos consultada dinamicamente na Gemini Developer API.
- Envio de mensagens com histórico de contexto e respostas em fluxo contínuo (streaming).
- Anexos de arquivos/imagens selecionados pelo Storage Access Framework.
- Seleção de pastas com concessão de acesso persistente pelo Android e listagem de até 100 arquivos no total entre as pastas conectadas para anexação manual.
- Entrada de voz por reconhecimento de fala do Android, com pedido de permissão do microfone.
- Captura pontual de tela via MediaProjection, com confirmação do Android e anexo manual à conversa.
- Chave da API cifrada com AES/GCM e chave mantida no Android Keystore.
- Atalho opcional Gemini Desktop na área de Configurações rápidas do Android; o usuário precisa adicioná-lo manualmente no editor de blocos.

### Ainda não é paridade completa com o Gemini Desktop
A implementação atual é a fundação nativa e funcional do espaço de conversas, não uma reprodução integral de todos os recursos do cliente Desktop. Compartilhamento contínuo de tela, modo agente com execução de tarefas, integrações OAuth com Gmail/Drive/Calendar, câmera e chat flutuante ainda precisam ser implementados e testados. A captura atual é pontual e sempre exige consentimento do sistema.

O pacote macOS fornecido é um aplicativo compilado para macOS (Swift/SwiftUI e componentes WebKit/React integrados), não o projeto-fonte. Os dois EXE fornecidos são instaladores do Google Updater, não os binários instalados do Gemini Desktop. Por isso, a versão Android precisa ser uma reimplementação nativa baseada nos comportamentos e APIs públicas, não uma conversão binária dos instaladores.

## Conexão com os servidores do Google

As chamadas de modelos, geração e streaming são feitas diretamente pelo APK para o endpoint HTTPS oficial `generativelanguage.googleapis.com` do Google. Não há servidor intermediário próprio, proxy externo ou serviço de terceiros no caminho das mensagens.

## Limite de autenticação atual

A versão atual usa a **Gemini Developer API** com uma chave criada no Google AI Studio. Ela não reaproveita automaticamente a sessão, o histórico sincronizado, os recursos premium nem a assinatura do aplicativo Gemini para consumidores. Integrações com serviços Google exigem autenticação OAuth e permissões próprias; uma chave da Gemini API não substitui essas autorizações.

## Toolchain

- Android compile SDK: API 37.2 (nível secundário da API 37)
- Android target SDK: 37
- Android minimum SDK: 26
- JDK: 27
- Gradle: 9.9.3
- Android Gradle Plugin: 9.6.0-alpha09
- Kotlin / Compose plugin: 2.5.0
- Compose BOM: 2026.12.00

O `compileSdk` usa o nível secundário 37.2 porque as versões atuais das bibliotecas Compose exigem API 37.1 ou superior.

## Compilar localmente

```bash
gradle --no-daemon assembleDebug assembleRelease
```

O APK de desenvolvimento instalável fica em `app/build/outputs/apk/debug/app-debug.apk`. O APK de release gerado pelo workflow é unsigned até que uma chave de assinatura de release seja configurada no repositório.

## GitHub Actions

A workflow **Build Gemini Desktop Mobile APK** é executada ao atualizar os arquivos Android ou pode ser iniciada manualmente pela aba Actions. Quando cada build termina com sucesso, o APK instalável e seu SHA-256 são arquivados automaticamente em uma **nova Release Android**, identificada pela versão do app e pelo número único da execução (`android-v<versão>-build.<número>`). O botão **Versões Android** aponta para a lista geral de Releases, portanto cada nova versão aparece ali automaticamente sem precisar editar o botão. Reexecutar a mesma execução atualiza apenas a Release daquele build; novas execuções criam novas versões. O `versionCode` Android também recebe o número da execução para permitir atualizações instaladas por cima da versão anterior. A Release original `Gemini` permanece reservada aos instaladores Windows/macOS enviados para análise.