# Scam Check

A phone line for someone who has just had a worrying call or text. They ring, say what happened, and hear the one thing to do next. If they want, it texts or rings a family member.

## What it will never do
- Ask for a PIN, password, code or card number. If a caller starts reading one out, it stops them and does not keep it.
- Say that a call or message is safe or genuine.
- Contact family before the caller has said yes and confirmed the number.
- Record the call.

These rules are fixed in code. An AI model may only help recognise the scam or make the advice more careful. It never writes the advice.

## Try it on your computer
Needs Java 21 or later and Maven. No account or key is needed.

```bash
mvn package
java -jar target/scam-check-0.1.0.jar    # then open http://127.0.0.1:8095
```

Press **Talk** to have the conversation out loud, or type what a caller would say. No call is made and no text is sent. Talking works in browsers that can recognise speech, such as Chrome, and uses the browser's own speech service, which may send the sound to its maker.

## Run it on a real phone line
Twilio Conversation Relay carries the call. Point your Twilio number's voice webhook at `https://your-address/voice` and set:

| Variable | What it is |
|---|---|
| `PUBLIC_URL` | The https address Twilio uses, with no slash at the end |
| `TWILIO_ACCOUNT_SID`, `TWILIO_AUTH_TOKEN` | From the Twilio console |
| `TWILIO_NUMBER` | The number texts and family calls come from |
| `NEBIUS_API_KEY`, `NEBIUS_MODEL` | Optional. Without them the fixed rules work alone |

Setting `PUBLIC_URL` switches the practice page off. Every request must carry a valid Twilio signature. Only UK mobiles can be contacted, and there are daily limits on calls and family contacts in `application.yaml`.

To use Docker: `docker build -t scam-check .`, then pass the same variables with `--env-file`.

[docs/design.md](docs/design.md) explains how it works and what has been tested.

## Licence
MIT
