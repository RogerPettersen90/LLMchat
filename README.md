# LLMchat

A lightweight, native Android chat client for a **self-hosted Ollama server**, built
with Kotlin + Jetpack Compose. It streams responses token-by-token in real time.

## Features

- Async streaming from the Ollama **`/api/chat`** endpoint (`"stream": true`).
- NDJSON parsed line-by-line; each `message.content` delta is emitted as it arrives.
- Kotlin Coroutines + `Flow` carry tokens from the network layer to the UI.
- **Dynamic model selection**: fetches installed models from **`/api/tags`** on
  startup and offers them in a dropdown under the title. If the configured model
  isn't installed, the first available one is selected automatically.
- **Multiple chat sessions**: a `ModalNavigationDrawer` with "+ New chat", a list of
  sessions (auto-titled from the first message), select-to-switch, and delete.
  Each session owns an independent `List<ChatMessage>`.
- **Persistent history (Room)**: sessions and messages are saved to a local SQLite
  database, so conversations survive a full app restart. The sidebar loads on launch
  (recent-first); each session's history is lazy-loaded on selection.
- MVVM: a `ChatViewModel` owns the session list + active id; the streaming
  assistant message grows in place.
- **Thinking & loading states**: an animated "Model is thinking…" indicator
  (pulsing dots) before the first token, and a collapsible grayed-out italic
  **Reasoning** box for any `<think>…</think>` content the model streams.
- **Live streaming UX**: while a response streams, the input field is disabled
  ("Generating…") and the Send button becomes a **Stop** button to abort.
- **Markdown rendering**: assistant replies render Markdown (bold, lists, code blocks,
  links) via `compose-markdown`/Markwon. Text, link, and code-block colors track the
  active day/night theme, and partial syntax renders safely during streaming.
- Compose UI: scrollable conversation, auto-scroll to bottom, distinct user/assistant
  bubbles (left-aligned text).
- In-app **Settings** dialog with a **Sync** button next to the Base URL that tests
  the connection via `/api/tags`, saves the URL on success (green check + model
  count), and surfaces an inline error + Snackbar if the server is unreachable.
  Syncing clears the previous server's models **and the active selection** first,
  so the toolbar only ever reflects the currently connected server. When no models
  are loaded the selector shows a muted "No models available" and is disabled.
- **Day / Night theme**: a Sun/Moon toggle in the top app bar (system dark-mode is
  intentionally ignored), persisted in `SharedPreferences` and applied app-wide via
  `LLMchatTheme(darkTheme)` with animated color transitions.
- Minimalist Material 3 styling: soft tonal chat bubbles, organic corner radii,
  a top bar blended into the background, a rounded input field, and a slim (264dp)
  navigation drawer that keeps the active chat visible.

## Architecture

```
app/src/main/java/com/example/llmchat/
├── MainActivity.kt              # Compose host
├── data/
│   ├── ChatModels.kt            # ChatMessage, OllamaRequest/Response, OllamaTags
│   ├── OllamaRepository.kt      # streamChat() -> Flow<String>; fetchModels() -> List<String>
│   ├── ChatRepository.kt        # persistence facade over the Room DAO
│   └── local/                   # Room: entities, ChatDao, LLMchatDatabase
└── ui/
    ├── ChatViewModel.kt         # ChatUiState (sessions + config + models), ChatSession
    ├── ChatScreen.kt            # drawer, model dropdown, bubbles, input bar, settings
    └── theme/Theme.kt           # Material3 color scheme
```

Data flow: `ChatScreen` → `ChatViewModel.sendMessage()` →
`OllamaRepository.streamChat()` (emits deltas on `Dispatchers.IO`) →
ViewModel appends each delta to the streaming assistant message → Compose recomposes.

## Configure your server

Defaults live in `ChatConfig` (`ui/ChatViewModel.kt`):

```kotlin
const val DEFAULT_BASE_URL = "http://100.96.36.88:11434"  // your Tailscale IP
const val DEFAULT_MODEL = ""                               // auto-picked from /api/tags on boot
```

Edit those, or change them at runtime via the ⚙️ **Settings** dialog in the app.
Point the Base URL at your Tailscale/Cloudflare address (no trailing `/api/chat` —
the repository appends `/api/chat`).

> **Cleartext HTTP** is enabled (`usesCleartextTraffic="true"`) so a plain
> `http://…:11434` server works. For public exposure, prefer HTTPS.

## Build & run

Requires the Android SDK and a JDK 17+. `local.properties` must point `sdk.dir`
at your SDK (already set for this machine; regenerate on another).

```bash
./gradlew :app:assembleDebug      # build the APK
./gradlew :app:installDebug       # install on a connected device/emulator
```

Make sure your device can reach the Ollama host (same Tailnet, or a public URL).
Ollama must be started with `OLLAMA_HOST=0.0.0.0` so it listens beyond localhost.
