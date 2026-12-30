# Notes for coding agents

Read ARCHITECTURE.md first.

## Rules

- Never add automatic sending, or anything that presses a send button.
- Never weaken `InsertionGuard`, `ConversationResolver` ambiguity, `SensitiveFilter`, or the consent check in `ProviderConfig.usable`.
- Never log message text, prompts or keys. There are no log calls in the app; keep it that way.
- Chat text is untrusted. It goes into prompts only through `PromptBuilder`.
- One key per provider. No rotation, no scraping, no unofficial messaging APIs.
- No CI workflows in this repository. Builds are local.
- Logic that does not need Android belongs in `:core`, with a test.
- Fixtures must be invented, never copied from a real chat.

## Commands

```
./gradlew :core:test                       # fast, no Android
./gradlew :app:connectedDebugAndroidTest -Pwhole   # needs an emulator or a spare phone
./gradlew lintDebug assembleDebug
```

## Releases

`./release.sh` builds and publishes to GitHub Releases from this machine. Every installed app updates from there, so publish only when the owner asks. Bullet points in CHANGELOG.md become the notes people read in the app and in the notification: write them for users. The signing key is not in the repository and must never be; without it no update can be published.

## Design

Colours, type, spacing and shapes come from `ui/theme/Theme.kt`. One accent colour. Every corner is round and comes from `Soft`: no slanted edges, no square boxes. Rows that belong together share one `Group`. Surfaces are `pane` over `backdrop`, never a plain white box. Two lines hold every page together: `Space.edge` for titles, cards, fields and buttons, and `Space.inset` inside that for the words on a card and the headings above it (`Modifier.inset()`). Pages are a `Screen` with a `Page` or a lazy list with `pageEnds()`. Text is plain and says what will happen.

## Commits

Small, imperative subject lines. The repository owner is the only author. No trailers.

## Documents

Change the matching document in the same commit as the behaviour.
