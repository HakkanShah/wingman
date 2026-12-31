# Visits to the website

`docs/assets/visits.js` reports a visit to `api/visit.js`, which shows it in a Discord channel: one card for each visit, updated while it lasts, and a message for each click on Download. The app has nothing like this.

The Discord webhook is a secret. Anyone who has it can write to the channel or delete the webhook, so it is only ever set as `DISCORD_WEBHOOK` where `api/visit.js` runs (made for Vercel, whose headers give the place), never in the website or this repository. `data-to` on the script tag in `docs/index.html` holds the address of the relay; while it is empty, nothing is counted.

It runs as the Vercel project `wingman-visits`. A new or changed `DISCORD_WEBHOOK` counts from the next deployment.
