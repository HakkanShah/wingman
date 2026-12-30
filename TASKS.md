# Tasks

## Needs a real phone

Work through the checklist in TESTING.md on a Realme 8i, or any Android 13 phone. On a Realme with Android 13, WhatsApp 2.26.49.97 was read correctly and Groq answered (version 1.0.0). Telegram still has to be confirmed there, and so do the changes since 1.3.0, above all how smooth it is there. So does a quiet update on a Realme, whose Android may ask although it need not.

## Next

- Adjust adapters and add fixtures if the phone check finds layout differences.
- An app interface in Hindi and Bengali.
- Search by meaning with a small on-device embedding model, if keyword search proves too weak.

## Known gaps

- The signing key is a debug key kept by the owner outside the repository. If it is lost, nobody can update without uninstalling.
- New versions are noticed within about an hour, not at once: there is no server that could push. A battery saver can delay it further.
- Telegram secret chats and other screens that block screen reading cannot be read.
- Group chats: replies are suggested for the group as a whole, without choosing whom to answer.
- Forks of Telegram and WhatsApp are not supported.
