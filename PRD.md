# Product requirements

## Problem

Writing a good reply takes the whole conversation into account, not just the last message. Pasting chats into an AI app loses that context, breaks the flow, and has to be repeated every time.

## What Wingman does

1. Reads the open chat in apps the user switched on, and optionally their notifications.
2. Keeps a separate memory per chat: messages, a rolling summary, facts and promises, and how the user writes there.
3. On request, suggests three different replies: the most natural, a shorter one, and a different angle.
4. Shows them one at a time in the floating button, which stretches to hold the reply, so that the chat stays readable.
5. Types the chosen reply into the message box. The user sends it.

## Requirements

| Area | Requirement |
| --- | --- |
| Control | Nothing is sent automatically. Nothing is captured until an app is switched on. Nothing goes to a provider until the user asks for a reply or a summary (or switches on "Suggest before I ask", which is off by default) and has agreed to that provider. |
| Right chat | A reply is only inserted if the same chat is still open. Text the user had typed is replaced only by tapping a reply, and one tap on Undo puts it back. |
| Separation | Chats with the same name are never merged. If Wingman cannot tell them apart it says so. |
| Honesty | The app says where its history came from: seen on screen, notifications only, or imported. |
| Space | Only one reply is on screen at a time. The modes and changes are a small wheel that opens on request and closes by itself. Gestures are explained once per user. |
| Cost | No request per incoming message. Prompts stay within a chosen budget. Reopening a chat with nothing new costs nothing. Daily limits per provider. |
| Failure | Every provider error is explained in plain words with a next step. Configured fallbacks are tried in the user's order. |
| Updates | New versions arrive by themselves where Android allows it, never while the user is in the app or in a chat. Otherwise one notification and one tap. Downloading and installing by itself can be switched off. |
| Look | Black, off-white and one red. Soft, rounded shapes everywhere. Light and dark. The app is panes of glass over a softly lit ground; nothing is plain white. Over a chat everything is one piece of clear glass that moves like a drop; it is always dark, whatever theme the app has. |

## Languages

Replies follow the language of the chat, including English, Hindi, Hinglish, Bengali and romanised Bengali. The app's own interface is in English.

## Not included

- Automatic sending.
- Reading apps other than the supported ones.
- Photos, voice notes, stickers and other media.
- Recovering history the user has neither seen since installing nor imported.
- Replying from the notification shade, and a custom keyboard. The overlay covers the same need with fewer permissions.
- An on-device model. `OnDeviceEngine` in `:core` marks where one would plug in. None ships and the app does not pretend otherwise.

## Google Play

This build is meant for direct installation. Publishing on Play would need review of Google's AccessibilityService policy: a prominent disclosure and consent (present in onboarding), a declaration form, and an argument that the use is allowed, since Wingman is not an accessibility tool. Approval is not assured. Newer Android versions with Advanced Protection turned on may block accessibility services from apps like this one.
