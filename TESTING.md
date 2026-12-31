# Testing

## Automatic

```
./gradlew :core:test lintDebug
./gradlew :app:connectedDebugAndroidTest -Pemulator -Pwhole
```

The second command needs an emulator or a spare phone (leave out `-Pemulator` for an ARM phone). `-Pwhole` keeps R8 from removing code that only the tests call. Do not run it on a phone where you use Wingman: it clears the saved providers and removes the app when done.

| Suite | Covers |
| --- | --- |
| `CaptureTest` | Reading WhatsApp and Telegram screens from invented fixtures, message side, drafts, unknown screens, chat exports, dates, one-time codes and card masking |
| `MergerTest` | Duplicates across scrolling, reopening and notifications; same-name contacts |
| `MemoryTest` | Ranking, extraction, language, style, summaries, token budget |
| `ReplyTest` | Prompt fences and injection, parsing broken answers, insertion checks |
| `ProblemTest` | What is said when there is no reply, countdowns, and trying again by itself only once |
| `SoundTest` | How often the wheel ticks, and announcing each set of replies once |
| `UpdateTest` | Version order, reading a release, refusing one without a checksum, redirects, throwing away a wrong file |
| `ProviderTest` | Request format, streaming, errors, rate limits, fallback, limits, cancellation, against a local web server |
| `RepositoryTest` | Real SQL: storing, search, import, retention, deletion, export |
| `SecurityAndCaptureTest` | Encrypted secrets, keys kept out of settings files, notification parsing |
| `ReplyEngineTest` | From a chat on screen to three replies, one request for repeats, closing early and scrolling, consent, summaries |
| `ScreensTest` | Every screen drawn in light or dark, small phone with large text, and the main buttons |

`CaptureTest`, `MergerTest`, `MemoryTest`, `ReplyTest`, `ProblemTest`, `ProviderTest`, `SoundTest` and `UpdateTest` run on the computer. The rest run on Android. `ScreensTest` saves a picture of each screen in the app's external files folder, under `screens`. `RepositoryTest` uses an in-memory database without encryption; the encrypted one is exercised by running the app.

## Checked for 1.5.1

Layout only, so the pages it touches were drawn again: Updates, Settings, More settings, Home and AI providers. The updater itself is the one checked for 1.5.0.

## Checked for 1.5.0

On the same emulator, with optimised builds of 1.5.0 and a made-up 1.5.1 on a stand-in for GitHub (`-Pfeed`). All three ways to update ended in the new version, with the chat, the settings and the accessibility service still there:

- Tapping Install on the Updates page: no question from Android, and Wingman opened again by itself.
- "Update now" in the notification while installs were not allowed yet: Android's switch opened, and after going back the update went on by itself.
- Nobody using the app: downloaded and installed in the background, then a notification said so.

Also seen: the offer on Home and its two permissions, the message when there is no connection, and both notifications with icon and notes.

Not checked: a real phone, whose maker may add questions of its own or Play Protect; Android 10 and 11, where Android always asks; and mobile data.

## Checked for 1.4.0

On an Android 13 emulator without hardware acceleration, against a stand-in chat app and a mock AI server, with the optimised build that is handed out.

- The first steps from start to finish: the films play, the logos react to the switches, steps show as done after coming back from the settings, and the back arrow and the buttons stay in place.
- A chat was read and stored without its one-time code, a tap on the W brought a reply, and a tap on the reply put exactly that text in the message box.
- Home, Settings and a chat open and close. Two quick taps on Settings and three on Back do not open anything twice and never leave an empty page.
- Holding the W on either edge, sliding and letting go picks a mode (checked on 1.3.1, not changed since).

The emulator is far too slow to judge smoothness in frames per second. What was measured there is work per frame: the first film now needs less than half of what it did before it was tuned.

On a real phone, version 1.0.0 read WhatsApp 2.26.49.97 and got replies from Groq. Version 1.3.0 showed the button and the wheel there, on a phone that does not blur behind windows. Not checked: 1.4.0 on a real phone, above all how smooth it is; how replies read with a real AI model; and Telegram on a real phone.

## On a phone

Tick each item on Android 13. Use a chat you do not mind sending to a provider.

Setup
- [ ] Pages, films and lists move without stutter.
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
- [ ] Settings, Something went wrong: Gmail opens with the address, a subject and `wingman-report.txt` attached. Open the file and check that nothing private is in it.
- [ ] If the button never appears, open Diagnostics and note the app version.

Replying
- [ ] Switch from one chat to another and tap the W at once: the replies are for the chat on screen.
- [ ] Send a message and tap the W within the same minute an answer came in: the replies are about the newest message.
- [ ] Close and open the replies again: the same ones appear at once, and the count of requests under Providers stays the same.
- [ ] After your own last message, the replies follow it up and do not answer it.
- [ ] In a chat with Meta AI, Wingman's Messages tab shows its answers, and the replies respond to them.
- [ ] After a photo, voice message or sticker, the replies do not talk about silence.
- [ ] In a chat with a lot of history, "Like me" uses your spelling and way of answering.
- [ ] Hold a reply, tap Shorter: three shorter versions appear.
- [ ] The button drags, snaps to an edge, stays above the keyboard and keeps its place after a restart.
- [ ] Tap the W: it flows out from its own place on either edge, words are easy to read on a light and a dark chat, and the chat behind is blurred (Settings > Battery saver switches blur off).
- [ ] A tap uses the reply, swipe up shows the others, and swipe sideways closes.
- [ ] The gestures are explained on the first reply only.
- [ ] Hold the W, slide and let go: that mode is used, and it is still set the next time in that chat. Tapping the W beside a reply opens the same wheel.
- [ ] Three different replies appear and sound right. The round arrow beside the wheel gives other ones.
- [ ] Tapping the reply fills the message box and does not send.
- [ ] With "Send when I tap a reply" on, in WhatsApp and in Telegram: a tap sends the reply once. With text already typed, it only replaces it and offers Undo.
- [ ] With nothing typed, the reply goes in without the word "Message" in front of it.
- [ ] With text already typed, the reply replaces it and Undo brings it back.
- [ ] While replies are showing, the chat still scrolls. Switching chats closes them.
- [ ] The pen beside the wheel opens a typing line just above the keyboard. Back returns to the replies.
- [ ] With "Suggest before I ask" on, the W opens with a reply when a message arrives, and when you open a chat with an unanswered message, once per message.
- [ ] Turning the wheel ticks once per mode and does not rattle when spun fast. Picking a mode sounds and feels different from passing one. Opening the wheel makes no tick by itself.
- [ ] Replies make one sound when the first can be read. Closing and opening the same ones again makes none. One that opens by itself does.
- [ ] No sound on silent, on vibrate, in Do Not Disturb or with Sounds off. Each style plays when it is picked in Settings. Music keeps playing at the same volume.
- [ ] Slang and swearing: "Keep it clean" and "Unfiltered" make a clear difference in a chat with a friend.
- [ ] Airplane mode gives a clear message, and trying again works once online.

Realme and other strict phones
- [ ] After an hour with the screen off, and after a reboot, the button still appears. If not, allow auto-launch and unrestricted battery use, then repeat.
- [ ] Clearing recent apps does not switch off the accessibility service.

Data
- [ ] Importing a WhatsApp export adds older messages once.
- [ ] Deleting a chat, and erasing everything, leaves nothing behind in the app.
