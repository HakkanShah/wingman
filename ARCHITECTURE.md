# Architecture

Two modules. `:core` is plain Kotlin with no Android types, so every rule that matters can be tested on a desktop. `:app` is Android: services, database, overlay and screens.

```
chat on screen ──> WingmanAccessibilityService ─┐
notification ────> NotificationCaptureService ──┤
exported .txt ───> ChatDetailViewModel ─────────┴─> ConversationRepository ─> Room (SQLCipher)
                                                                                   │
floating button ─> OverlayController ─> ReplySession ─> ReplyEngine <──────────────┘
                                                            │
                         ContextAssembler ─> PromptBuilder ─> ProviderRouter ─> Groq, Gemini, ...
                                                            │
        message box <── InsertionGuard <── user picks <── ReplyParser
```

## Capture (`core/capture`, `app/capture`)

- `NodeSnapshot` copies the accessibility tree into `UiNode`, capped at 1,200 nodes. Password fields are never read.
- A `PlatformAdapter` turns a `UiNode` tree into a `ScreenReading`, or returns null when it does not recognise the screen. Adapters use view ids and spoken descriptions. Message side is taken from delivery ticks and, failing that, from the bubble's place relative to its list. There are no fixed screen coordinates.
- `MessageMerger` aligns what is visible with what is stored (longest common subsequence), so scrolling, reopening and notifications do not create duplicates.
- `ConversationResolver` finds the stored chat. A shortcut id from notifications is a strong key. With several chats of the same name it compares messages, and answers "ambiguous" when that does not settle it.
- `SensitiveFilter` drops one-time codes and masks card numbers and passwords before anything is stored.
- The accessibility service listens only to enabled apps. While a chat is open it also receives window events from other apps, to know when the user leaves, but reads only windows of enabled apps. Events are debounced and unchanged screens are skipped.

## Memory

| Layer | Where |
| --- | --- |
| Raw messages | `messages`, with source and whether the time is exact |
| Recent | last 50 messages |
| Rolling summary | `conversations.summary`, extended with messages newer than `summarizedTo` |
| Facts, plans, corrections | `memories`, from `LocalExtractor` on the phone, from summaries, and from the user |
| Style | `StyleAnalyzer`, computed from the user's own messages in that chat, plus replies they edited |
| Search | `messages_fts` (FTS4), ranked by `MemoryRanker` on keywords and age |

`ContextAssembler` fills a token budget: recent messages first, then preferences, summary, memories and related older messages. Token counts are estimates. Search is by keywords; there are no embeddings.

## Prompts

`PromptBuilder` puts chat text between random markers that change on every request, strips look-alike markers from messages, and tells the model that the text is data. The strongest protection is structural: the model has no tools, its output is only ever shown as text, and a person decides whether to send it.

## Providers (`core/ai`)

`ProviderRouter` walks the user's list and skips providers that are off, not agreed to, over their daily limit or cooling down. It retries a brief network or server failure once, merges identical requests, and cancels the HTTP call when the panel closes. `HealthTracker` honours `Retry-After`. One key per provider: there is no key rotation. Plain HTTP is only allowed to private network addresses.

To add a provider: if it speaks the OpenAI format, add a `ProviderId` and its base URL in `OpenAiCompatibleProvider`. Otherwise implement `LlmProvider` and return it from `AppModule.clients()`.

To add a messaging app: implement `PlatformAdapter`, register it in `AdapterRegistry`, and add its package to `accessibility_service.xml`, the manifest `<queries>` and `SUPPORTED_APPS`. Add a sanitised fixture test.

## Overlay

The button is a plain `View` because it stays up for hours. The replies are Compose in their own window with their own lifecycle owner. That window wraps its content, sits just above the message box, and takes no focus, so the chat and its keyboard keep working. It becomes focusable only while the user types an instruction. Both use `TYPE_APPLICATION_OVERLAY`, or `TYPE_ACCESSIBILITY_OVERLAY` without the overlay permission. Nothing is shown on the lock screen.

Inserting: the service waits for the messaging app to be in front, reads the screen again, and `InsertionGuard` compares app, chat and draft. Only then is the text set, and the field is read back to confirm. If any step fails the reply goes to the clipboard, or nothing happens when the chat is wrong.

WhatsApp can report its grey "Message" placeholder as if it were typed text. `draftText` in `WhatsAppAdapter` recognises it by the hint, by known placeholder words, and by the voice button showing in place of the send button.

"Suggest before I ask" (`considerPeek` in `OverlayController`, off by default) waits for messages to settle, asks once per new incoming message, and keeps the answer cached so that opening all three costs no second request.

## Storage

The database is encrypted with SQLCipher. Its random key and the API keys are sealed with AES-GCM under an Android Keystore key. If that key is lost, the unreadable database is replaced with an empty one. Backup and device transfer are disabled.

## Background work

One daily WorkManager job applies the retention period. There is no polling and no foreground service.
