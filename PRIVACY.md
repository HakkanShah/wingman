# Privacy

Wingman has no server. Its developer receives nothing by itself: no messages, no analytics, no crash reports. The one exception is a mail you write and send yourself, see "Writing to the developer".

## Kept on the phone, encrypted

- Messages from apps you switched on, seen on screen, in notifications, or in files you import. They include what other people wrote to you.
- Per chat: a summary, short memories, your notes, your tone, and which suggestions you used.
- Your API keys. These are never exported and never written to logs.

Replies already written for a chat are kept for up to six hours, in memory only.

## Never kept

- Text in password fields.
- One-time codes. Card numbers and passwords in messages are masked. This uses patterns and can miss some.
- Anything from apps you did not switch on.

## Sent out, and when

When you ask for replies or for a summary, and only to providers you set up and agreed to. A request holds recent messages from that one chat, its summary and memories, older messages related to the topic, examples of how you write, up to six earlier moments from that chat (what they said and what you answered), a short portrait of how you talk to that person, up to four suggestions from that chat next to what you sent instead, the day and time of day, and the contact's name as shown. In a chat with few of your messages, it also holds your habits from your other chats with people you talk to in the same way: numbers and descriptions, such as "usually starts in lowercase", and, from fixed word lists, how you spell common words, laugh, greet, address people and swear. Up to eight short lines of yours from those chats can be added as examples of style. A line is only used if it has no digits and every word in it is a common filler, a swear word or one you have written to at least three people. Who you wrote it to is not sent, and nothing those people wrote is. **Options > See what is sent** shows the exact text.

**Suggest before I ask** is off until you switch it on. While it is on, a new message in a chat you have open also sends a request, without a tap. Each message is asked about once.

If **Keep summaries up to date** is on, a reply is now and then followed, once you haven't asked for another for over a minute, by one more request that extends the summary and the portrait of how you talk in that chat: the first time after 16 new messages, later after 40. If **Try the next one if one fails or is slow** is on, a request may go to the next provider on your list. One that has not begun to answer after about 3.5 seconds counts as slow (about a second if it was slow a moment ago), and then both have received the request.

What a provider does with the text is up to that provider. In particular, Google may use free-tier Gemini content to improve its products and have people review it, and many free models on OpenRouter log or train on what they get. Each provider's screen shows this before you agree. Terms change, so check them yourself.

Wingman asks GitHub every hour, and when you open the app, whether a new version is out, and downloads it from there. GitHub sees your internet address, as any website does. Nothing about you, your phone or your chats is sent along. Switching off **Update automatically** stops the download and the install, not this question.

Listing models and testing a key contact the provider without any chat content.

## Your controls

Pause everything, switch off an app, switch off memory for one chat, delete one message or memory, delete a chat, set how long messages are kept (6 months by default), export to JSON, delete all chats, or erase the whole app. Exported files are not encrypted.

Other people's messages are personal to them too. Consider that before sending a sensitive chat to a provider, and follow the rules that apply to you at work.

## Limits

Encryption protects the files on the phone. It does not protect against someone using your unlocked phone or against a rooted or compromised device. Copied replies go through the system clipboard.

## Writing to the developer

"Something went wrong" and "Request a feature" in Settings open Gmail (or your mail app, on a phone without it) with a text file attached. You see the mail, you can remove the file, and nothing is sent until you press send. The file holds:

- Your phone's model, Android version, screen, language, free memory and storage, and battery settings.
- Which messaging apps are installed and in which version, whether Wingman's permissions are on, and your settings.
- The providers you set up, their model and their last problem. Not their keys, and not the address or model of your own server.
- When and why Android closed Wingman, and the last 200 things the app did, such as "Replies from Groq in 2 s" or an error with its place in the code.

It holds no messages, no names of chats, no memories and no API keys. You can read all of it under **What is attached**. The list of events stays on the phone and is deleted when you erase Wingman. As with any mail, the developer also sees your mail address.

## The website

This is about hakkanshah.github.io/wingman only, not the app.

The website tells the developer about a visit, in a private Discord channel: the city and country your internet address points to (the address itself is not passed on), kind of device and browser, language, time zone, screen size, the site you came from, how long you stayed, how far you scrolled, which parts and links you opened, how much of the video you watched, how often and how long you played with the puppy, and whether you pressed Download. Your browser keeps a number of visits and the day of the last one, so that a second visit can be told from a first, and until you close the tab, what was counted in this visit, so that a reload is not counted twice. There is no name, no account and no advertising.

It passes through a small server on Vercel. Browsers that send "Do Not Track" or "Global Privacy Control" are not counted, and **Don't count my visits** at the bottom of the website switches it off for good on that browser.
