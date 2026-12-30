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
| `ReplyEngineTest` | From a chat on screen to three replies, one request for repeats, closing early and scrolling, consent, summaries |
| `ScreensTest` | Every screen drawn in light or dark, small phone with large text, and the main buttons |

`CaptureTest`, `MergerTest`, `MemoryTest`, `ReplyTest` and `ProviderTest` run on the computer. The rest run on Android. `ScreensTest` saves a picture of each screen in the app's external files folder, under `screens`. `RepositoryTest` uses an in-memory database without encryption; the encrypted one is exercised by running the app.

## Checked for 1.2.0

On an Android 13 emulator without hardware acceleration, against a stand-in chat app and a mock AI server, installed as an update over 1.1.0.

- Closing while the replies were still loading, opening again, closing and opening once more: one request in total.
- Tapping the W right after the chat on screen changed: the request was for the new chat.
- A new message while replies were open, with Suggest before I ask on: fresh replies that include it.
- Holding a reply and tapping Shorter: the request asks for shorter versions of that reply.
- Suggest before I ask: the reply slides up beside the W, stays about ten seconds, and a tap puts exactly that text in the message box.
- An unreachable provider shows one clear error with Try again.
- A one-time code left out of the request.

On a real phone, version 1.0.0 read WhatsApp 2.26.49.97 and got replies from Groq. Not checked: 1.2.0 on a real phone, how the prompt and the slang setting read with a real AI model, learning from edits over days of use, and Telegram on a real phone.

## On a phone

Tick each item on Android 13. Use a chat you do not mind sending to a provider.

Setup
- [ ] The animation on each step matches what the phone's own settings screens show.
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
- [ ] Switch from one chat to another and tap the W at once: the replies are for the chat on screen.
- [ ] Send a message and tap the W within the same minute an answer came in: the replies are about the newest message.
- [ ] Close and open the replies again: the same ones appear at once, and the count of requests under Providers stays the same.
- [ ] Hold a reply, tap Shorter: three shorter versions appear.
- [ ] The button drags, snaps to an edge, stays above the keyboard and keeps its place after a restart.
- [ ] Three different replies appear and sound right. The round arrow gives new ones.
- [ ] Insert fills the message box and does not send.
- [ ] With nothing typed, the reply goes in without the word "Message" in front of it.
- [ ] With text already typed, the reply replaces it and Undo brings it back.
- [ ] While replies are showing, the chat still scrolls. Switching chats closes them.
- [ ] The pen opens a typing line just above the keyboard. Back returns to the replies.
- [ ] With "Suggest before I ask" on, one reply slides up when a message arrives, once per message.
- [ ] Slang and swearing: "Keep it clean" and "Unfiltered" make a clear difference in a chat with a friend.
- [ ] Airplane mode gives a clear message, and trying again works once online.

Realme and other strict phones
- [ ] After an hour with the screen off, and after a reboot, the button still appears. If not, allow auto-launch and unrestricted battery use, then repeat.
- [ ] Clearing recent apps does not switch off the accessibility service.

Data
- [ ] Importing a WhatsApp export adds older messages once.
- [ ] Deleting a chat, and erasing everything, leaves nothing behind in the app.
