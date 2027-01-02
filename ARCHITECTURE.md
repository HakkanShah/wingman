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
| Recent | the newest 10 to 40 messages, depending on the budget. Once half of them are in, a break of 5 hours ends the list |
| Rolling summary | `conversations.summary`, extended with messages newer than `summarizedTo` |
| Facts, plans, corrections | `memories`, from `LocalExtractor` on the phone, from summaries, and from the user |
| Style | `StyleAnalyzer`, computed from the user's own messages in that chat. With fewer than 8, `Twin` borrows from chats of the same `Register` (how they say "you", swearing, formality, language), or else only numbers from all chats. `Twin.everyday` decides which lines may cross over. `Habits` adds spelling, laughs, greetings, swearing and rhythm from fixed word lists. `EditLearner` compares used suggestions with what was then sent, and `ReplyPolish` applies the clearest habits to each reply |
| How they answered | `Exchanges` pairs what was said with what the user wrote back, and picks the moments most like the present one by kind of message (`Move`), shared words and age. Words are compared by sound (`TextTokens.sound`), and rare ones count more. Computed, not stored |
| Portrait | one `VOICE` memory per chat, written with the summary, kept as it is once the user edits it |
| Search | `messages_fts` (FTS4), ranked by `MemoryRanker` on keywords and age |

`ContextAssembler` fills a token budget: recent messages first, then preferences, summary, memories and related older messages. `moment()` adds the day, part of the day and the age of the last message. Token counts are estimates. Search is by keywords; there are no embeddings.

Replies that were sent exactly as Wingman wrote them are left out of style, samples, exchanges and the portrait. Otherwise it would learn from itself. For the same reason a laugh is taken out of them before the prompt is built, and `Fillers` limits laughs and "bro" in every set of replies in code, because models ignore such a request. Formal tones (`Tone.formal`) get none of the user's style.

A bubble without a readable text view becomes a label such as `[photo]` (`Media`). Skipping it would make the user look like the last one to speak, and the reply would follow up instead of answering.

## Prompts

The model first writes what the other person meant (`read`, never shown) and then the replies. The messages waiting for an answer stand in a section of their own. `ReplyPolish` drops replies that repeat what was just said.

`PromptBuilder` puts chat text between random markers that change on every request, strips look-alike markers from messages, and tells the model that the text is data. The strongest protection is structural: the model has no tools, its output is only ever shown as text, and nothing is sent without a person tapping that very reply.

The system prompt is the same for every request, to the letter, so providers that cache a repeated beginning can use it. What changes least comes first in the user prompt, and the newest messages and the task last. `reminder()` repeats at the very end what would give a twin away at once: the right "you", never "bro" to someone who is never called that, and how often the user swears with this person.

## Not paying twice (`ReplyEngine`)

Replies are cached by a stamp of what would make them wrong: the newest message, the user's settings and notes for the chat, and the provider list. The mode is part of the request instead, so an earlier mode finds its replies again. The prompt itself is not the key, because scrolling and summaries change it without changing the answer needed. A request belongs to the engine, not to the open panel, so it finishes when the panel closes and a second caller joins it. The exception is a request still held back by a busy provider: when nobody waits for it any more, it is dropped before it is sent. `Board` holds what was last on screen per chat. All of this is in memory only and lasts six hours at most.

## Providers (`core/ai`)

`ProviderRouter` walks the user's list and skips providers that are off, not agreed to, over their daily limit or cooling down. It retries a brief network or server failure once, and merges identical requests. When a provider says nothing for 3.5 seconds (1.2 if it was overtaken in the last 10 minutes), the next one is asked as well, and the first usable answer wins. Background requests and a switched-off fallback never do this.

Every provider is told to think as little as it can, because that comes before the first word. A model that turns such an option down is asked without it until the app restarts. `HealthTracker` honours `Retry-After`. Several keys can be kept per provider (`Keys`), but one is in use and only the user changes which. There is no key rotation, and no switching to another model to get past a limit.

Free plans count tokens per minute. On Groq that is 8,000 for the default model, and the answer's token limit appears to be reserved up front, so three things keep requests apart:

- `LlmRequest.answerTokens` says what the replies themselves need. For gpt-oss and Qwen 3 on Groq the limit is that plus room to think. If an answer is ever cut off, that model gets the full limit until the app restarts.
- When every provider is busy and one is free again within 5 seconds, the router waits and asks it once more. Longer limits go back to the caller, where the line shows a countdown and tries once more.
- Background summaries (`background = true`) wait for a `Lull`, 75 seconds without a request for a reply, and never wait for or cool down a provider. `Summarizer` caps the messages it sends.

Plain HTTP is only allowed to private network addresses.

To add a provider: if it speaks the OpenAI format, add a `ProviderId` and its base URL in `OpenAiCompatibleProvider`. Otherwise implement `LlmProvider` and return it from `AppModule.clients()`.

To add a messaging app: implement `PlatformAdapter`, register it in `AdapterRegistry`, and add its package to `accessibility_service.xml`, the manifest `<queries>` and `SUPPORTED_APPS`. Add a sanitised fixture test.

## Overlay

A problem carries a link (`Links`) to the screen and field that solves it. `MainActivity` accepts only links from that list, because any app can start it. Going back from such a screen returns to the chat.

The button is a plain `View` because it stays up for hours. The replies are Compose in a window of their own with their own lifecycle owner. `LineLayout` decides where that window belongs (`Place`): grown from the button, centred on it for the wheel, or full width for an instruction. `settle` moves it there and keeps it there when the chat moves. The window takes no focus, so the chat and its keyboard keep working. It becomes focusable only while the user types an instruction. Both use `TYPE_APPLICATION_OVERLAY`, or `TYPE_ACCESSIBILITY_OVERLAY` without the overlay permission. Nothing is shown on the lock screen.

The glass has three parts. `Drop` is the movement: a spring that takes the shape from the button to its full size, and from one size to the next. `GLASS` is a small shader (Android 13 and later; older versions get a tint with a bright rim) that lights the edge. The blur behind it comes from the system: the window belongs to a `Dialog`, because only that lets an app ask for `setBackgroundBlurRadius`. Blur follows the window and not the shape, so `frost` switches it on only when the drop is at rest. Wingman never sees the blurred pixels.

Holding the button opens the wheel under a finger that is still down. The button's view keeps receiving that finger, invisibly, and passes it on as `Thumb`; removing the view would end the gesture.

Tapping the button reads the screen again before anything is written (`OverlayHost.current`), because the last reading can be from the previous chat. While replies are open, `ReplySession.chatMoved` watches for a message that is really newer: replies still being written start over, finished ones get a "New message" line, and a message the user sent, or starts to type, closes them.

When no reply can be written, `Problem` in `core/reply` turns the failure into a title, a short line and at most one button, and `ProblemLine` shows them in the same glass as a reply. If a provider is back within 90 seconds, `ReplySession.stop` waits and asks again by itself. It does so once: a second failure waits for the user. The wait ends with the panel, and holds while the user types an instruction or has the wheel open. TalkBack hears the sentence once, not each second.

Inserting: the service waits for the messaging app to be in front, reads the screen again, and `InsertionGuard` compares app, chat and draft. Only then is the text set, and the field is read back to confirm. If any step fails the reply goes to the clipboard, or nothing happens when the chat is wrong.

WhatsApp can report its grey "Message" placeholder as if it were typed text. `draftText` in `WhatsAppAdapter` recognises it by the hint, by known placeholder words, and by the voice button showing in place of the send button.

"Suggest before I ask" (`considerPeek` in `OverlayController`, off by default) waits for messages to settle, asks once per new incoming message that wants an answer (`ReplyNeed`), and then opens the same glass with all three replies. It leaves after 15 seconds unless it is touched.

The sounds (`Sounds`, a `SoundPool`) are loaded the first time replies open and released with the service. They take no audio focus, and the ringer and Do Not Disturb are checked each time one is about to play. `Pace` and `Arrival` in `core/sound` decide how often the wheel ticks and when replies are announced: once per set (`PanelState.set`), as soon as one can be read, and not for replies that were written before, unless they opened by themselves. `video/sounds.py` makes the files, in the styles of `SoundStyle`.

"Send when I tap a reply" (`sendOnTap`, off by default) presses the app's own send button after the reply is in the box. `SendRule` decides when a tap is enough. `WingmanAccessibilityService.send` checks chat and text again right before, finds the button with `PlatformAdapter.isSend`, presses once and looks whether the box is empty. It never tries twice.

## Moving between pages

The W on Home is drawn with OpenGL ES 2 on its own thread (`MarkView`) and moved by `Mind`, plain Kotlin that knows nothing about chats, only that a new message came in. `Opening` moves the same mind before Home takes it over, drawn on a surface above the window so that a busy start cannot make it stutter. The button over chats uses pictures of the W from 48 sides instead, because it is on screen for hours. `MainScreen` holds the three places of the app, Chats, Style and Settings, under one route and keeps the scroll position of each. `AppNavigation` slides solid pages over each other and only lets the page that has arrived navigate. `SettingsStore.latest` and `ProviderStore.latest` give a new page its values for the first frame. Work that takes time, such as reading a user's style from their messages, runs off the main thread and joins the page later. The onboarding films (`Films.kt`) are each one canvas drawn from one clock, so nothing is composed or laid out while they play. `Puppy` is the mark's other shape: the same `Mind` moves both, `Puppy` adds a face, ears, a tail and the way from one shape to the other. Its mesh comes from `video/puppy.py`: the halves of the W and the head and body each carry a second shape in which they meet, so the change is one blend on the graphics chip. It is only drawn while it is there, the W alone still takes the old short path.

The debug APK goes through R8 with the same key as before, because Compose draws much faster optimised. Instrumented tests need `-Pwhole`.

## Storage

The database is encrypted with SQLCipher. Its random key and the API keys are sealed with AES-GCM under an Android Keystore key. If that key is lost, the unreadable database is replaced with an empty one. Backup and device transfer are disabled.

## Background work

Two WorkManager jobs: one applies the retention period once a day, one looks for a new version every hour. There is no foreground service.

## Updates (`core/update`, `app/update`)

`ReleaseFeed` reads the newest GitHub release and downloads its APK. `Updater` knows the whole way: found, downloaded, handed to Android, reopened. The screens only show its state.

- A release counts only if it is published, newer by version number, and has an APK with a checksum. The file must match the size and checksum. Android then checks that it is signed with the same key as the installed app, which is what protects against a tampered release.
- From Android 12 an app may replace itself without a question once the user has allowed it to install apps. The hourly job does that only while neither Wingman nor a chat it helps in is on screen, because installing closes the app. If Android asks anyway, that version is left for the user.
- On Android 10 and 11, without that permission, or on mobile data, a notification offers the update instead. Each version is announced once.
- `UpdateStore` writes at once, since installing ends the process. `UpdateReceiver` hears the result and runs first in the new version.
- `release.sh` publishes. It refuses to if the signing key is not the one installed apps know. `-Pfeed=http://...` points a build at another server for trying the updater.

## Reports

`Journal` keeps the last 200 things the app did, in `no_backup/journal.txt`. Only fixed words go in: never a message, a name, a key or an exception's text, because Android quotes data in those (`Trace` writes the kind and the place). `Reporter` adds checks, phone, settings, providers and why Android ended the app, and `Report.of` passes every line through `Scrub`, which also knows the user's own keys. `Mail` hands the file to Gmail through a `FileProvider` that can share the folder `cache/report` and nothing else. The app is not obfuscated, so that a stack trace can be read.
