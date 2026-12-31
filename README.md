# Wingman

An Android app that helps you answer messages. It remembers your chats on your phone and suggests three replies inside WhatsApp, WhatsApp Business and Telegram. Tap the floating W and it opens with one: tap the reply to use it, swipe up for another, then change it if you like and press send yourself. If you prefer, one switch lets the tap send it too. Wingman never sends anything you did not tap.

- Android 10 or later. Built with Android 13 phones such as the Realme 8i in mind.
- Bring your own key: Groq, Google Gemini, OpenRouter, Cloudflare Workers AI, or any OpenAI-compatible server.
- No account, no server of ours, no analytics.

[Website and video](https://hakkanshah.github.io/wingman/) · [Download](https://github.com/HakkanShah/wingman/releases/latest)

## Install

1. Download the APK from [Releases](https://github.com/HakkanShah/wingman/releases/latest) on the phone and open it. Allow your browser or file manager to install unknown apps if asked. Play Protect may warn about an app it does not know.
2. Open Wingman and choose your apps.
3. Turn on the accessibility service. Android 13 and later block this for apps installed from a file: open **App info**, tap the three dots, choose **Allow restricted settings**, then turn on **Wingman reply assistant** under Accessibility.
4. Allow notification access (optional) and display over other apps (recommended).
5. In **AI providers**, add a key, read the data note, agree to it, tap **Test**, then **Save**.
6. Open a chat, tap the W, and tap a reply.

The setup screens show each of these steps as a short animation.

On Realme, Oppo and other phones that stop background apps, also allow auto-launch and unrestricted battery use for Wingman.

## Updates

Wingman looks for new versions on this repository's Releases page. Allow it to install apps once and it updates itself while you are not using it (Android 12 or later). Otherwise it tells you and one tap installs. **Settings > Updates** has the switch and what's new.

## Something wrong, or an idea?

**Settings > Talk to the developer** opens Gmail with the address filled in and a report attached. The report is about the app and your phone, never about your chats. See [Privacy](PRIVACY.md#writing-to-the-developer).

## Build

Needs JDK 17 or later and the Android SDK (platform 37.2, build-tools 37). Put the SDK path in `local.properties` as `sdk.dir=...`.

```
./gradlew clean :core:test lintDebug assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/`. The app tests run on a device; see TESTING.md.

Debug builds are not debuggable, because Android runs debuggable Compose apps much slower. Add `-Pdebugger` when you need to attach a debugger. They are signed with the debug key of the machine that built them. An APK from another machine will not install over it; uninstall first, which deletes Wingman's data.

## Website and video

`docs/` is the website, plain files that GitHub Pages serves from the `main` branch. The download buttons always lead to the latest release. Run `python3 stamp-site.py` before you commit a change there, so that browsers do not mix the new page with old files they kept. After changing the puppy (`video/puppy.py`), run `python3 video/puppy_web.py` first, which packs it for the page. `video/` holds the product video as code: serve the repository with any local web server and open `video/scene.html` to watch it live, or run `video/render.sh` to make the two video files again, music included. That needs Node with Playwright, ffmpeg, fluidsynth, the FluidR3 soundfont (`fluid-soundfont-gm`, MIT licence, by Frank Wen) and the Python packages numpy, scipy, mido and pedalboard. The music was made for this video by `video/music.py`.

## Documents

[PRD](PRD.md) · [Architecture](ARCHITECTURE.md) · [Privacy](PRIVACY.md) · [Testing](TESTING.md) · [Tasks](TASKS.md) · [Changelog](CHANGELOG.md) · [Notes for coding agents](AGENTS.md)

The WhatsApp and Telegram logos come from [Simple Icons](https://simpleicons.org) (CC0). They are trademarks of their owners, who have nothing to do with this app.

The Archivo typeface is used under the SIL Open Font License, see `licenses/Archivo-OFL.txt`.
