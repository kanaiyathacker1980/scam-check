# Scam Check: design

**Who it is for:** someone, often older, who has just had a worrying call or text and wants calm advice now.

**Done means:** they ring a number, say what happened, and within a minute know the one thing to do next.

## Safety rules (fixed in code, never left to an AI model)
1. Never ask for a PIN, password, code or card number. If the caller starts reading one out, stop them, and do not keep it.
2. Never say that something is safe or genuine.
3. If money or details have already gone, send them to their bank first.
4. Text or ring a family member only after the caller says yes and confirms the number.
5. Never say a text was sent, or that someone was reached, unless it is true.
6. No call recording.
7. The AI model can only make the advice more careful. It picks from the list of known scams, or says money has gone. It never writes advice, and one kind sentence is all of its own wording a caller can hear. That sentence is dropped if it mentions numbers, asks a question or says anything is safe.

## How it works
`Agent` runs one call. Each thing the caller says goes through `Speech` (numbers and yes/no), `Harm` (has anything already gone?) and `ScamType` (which known scam it sounds like). `TextSender` sends texts.

`StoryReader` asks an AI model (Nebius Token Factory) what kind of scam a story sounds like. If it is slow, broken or switched off, the fixed rules carry on alone. Anything that sounds like a secret, or has a long number in it, is never sent to it.

The practice page can speak and listen using the browser's own speech service. It is for trying the conversation only: the phone line does not use it.

`VoiceController` answers Twilio's web requests and `RelayHandler` holds the live conversation over Conversation Relay.

**Bringing the family in:** once the number is confirmed, the caller can choose to have that person rung and joined to the call. The person hears who is calling and must press 1, so an answering machine never joins. If nobody joins, they get the text instead. If money has already gone, the call is not offered, because ringing the bank comes first.

**Keeping the bill safe:** every Twilio request must carry a valid signature, only UK mobiles can be rung or texted, and there are daily limits on calls and on family contacts.

## Phases
1. Conversation, safety rules, tests and a try-it page on this computer. **Done.**
2. AI model behind the safety rules. **Built, not yet tried with a real model.**
3. Twilio Conversation Relay phone line, texts and family call. **Built, not yet tried on a real call.**
4. Write-up and video for the Twilio Voice AI and Nebius AI Builder hackathons.

## Not included
Listening to live calls, connecting to banks, an app.
