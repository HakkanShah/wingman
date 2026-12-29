# Testing

## Automatic

```
./gradlew :core:test lintDebug
./gradlew :app:connectedDebugAndroidTest -Pemulator
```

The second command needs an emulator or a spare phone (leave out `-Pemulator` for an ARM phone). Do not run it on a phone where you use Wingman: it clears the saved providers and removes the app when done.

| Suite | Covers |
| --- | --- |
| `CaptureTest` | Reading WhatsApp and Telegram screens from invented fixtures, message side, drafts, unknown screens, chat exports, dates, one-time codes and card masking |
| `MergerTest` | Duplicates across scrolling, reopening and notifications; same-name contacts |
| `MemoryTest` | Ranking, extraction, language, style, summaries, token budget |
| `ReplyTest` | Prompt fences and injection, parsing broken answers, insertion checks |
| `ProviderTest` | Request format, streaming, errors, rate limits, fallback, limits, cancellation, against a local web server |
| `RepositoryTest` | Real SQL: storing, search, import, retention, deletion, export |
| `SecurityAndCaptureTest` | Encrypted secrets, keys kept out of settings files, notification parsing |
| `ReplyEngineTest` | From a chat on screen to three replies, cache, consent, summaries |
| `ScreensTest` | Every screen drawn in light or dark, small phone with large text, and the main buttons |

`CaptureTest`, `MergerTest`, `MemoryTest`, `ReplyTest` and `ProviderTest` run on the computer. The rest run on Android. `ScreensTest` saves a picture of each screen in the app's external files folder, under `screens`. `RepositoryTest` uses an in-memory database without encryption; the encrypted one is exercised by running the app.

## Checked for 1.0.0

On an Android 13 emulator without hardware acceleration, against a stand-in chat app that imitates a WhatsApp screen and a mock AI server:

- Onboarding, the floating button, dragging it, and keeping its place, chats and providers across an app update.
- Three replies from the chat on screen, inserted into the message box without sending.
- Asking before touching a draft, refusing to insert into a different chat, and leaving a one-time code out of what is stored and sent.

Not checked: any real phone, the real WhatsApp and Telegram apps, or a reply from a real AI provider. Android reported the app as slow to start on this emulator, so start-up speed also needs a look on a phone.

## On a phone

Tick each item on Android 13. Use a chat you do not mind sending to a provider.

Setup
- [ ] Opening film plays once, and a tap skips it. The app opens within a few seconds, with no "not responding" message.
- [ ] Accessibility: "restricted setting" appears, App info > Allow restricted settings fixes it.
- [ ] Coming back from each settings screen, the step shows as done.
- [ ] A provider test succeeds, and a wrong key says so.

Reading, for WhatsApp, WhatsApp Business and Telegram
- [ ] Opening a chat shows the button within a second. Leaving it, or locking the phone, hides it.
- [ ] Wingman lists the chat with the right name, and your messages are on the right side.
- [ ] Scrolling up and down does not create duplicates.
- [ ] A new message with the chat closed appears in Wingman.
- [ ] An OTP message is not stored.
- [ ] If the button never appears, open Diagnostics and note the app version.

Replying
- [ ] The button drags, snaps to an edge, stays above the keyboard and keeps its place after a restart.
- [ ] Three different replies appear and sound right. "Show others" gives new ones.
- [ ] Insert fills the message box and does not send.
- [ ] With text already typed, Wingman asks first.
- [ ] Open the panel, switch chats, insert: nothing goes into the wrong chat.
- [ ] Back closes the panel. The keyboard does not cover the instruction field.
- [ ] Airplane mode gives a clear message, and trying again works once online.

Realme and other strict phones
- [ ] After an hour with the screen off, and after a reboot, the button still appears. If not, allow auto-launch and unrestricted battery use, then repeat.
- [ ] Clearing recent apps does not switch off the accessibility service.

Data
- [ ] Importing a WhatsApp export adds older messages once.
- [ ] Deleting a chat, and erasing everything, leaves nothing behind in the app.
