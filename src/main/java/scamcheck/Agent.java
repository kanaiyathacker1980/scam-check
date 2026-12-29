package scamcheck;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

/** One phone call. Not thread-safe: each call has its own agent. */
public class Agent {

    public static final String GREETING = "Hello, this is Scam Check. I'm a computer, not a person."
        + " Tell me what happened, but please don't tell me any PINs, passwords or card numbers.";

    private static final String STOP = "Please stop there. I never need a PIN, password, code or card number,"
        + " and I haven't kept what you said. ";
    private static final String URGENT = "Please ring your bank right now, on 159 or the number on the back of your card."
        + " Tell them what happened and ask them to stop any payments. This happens to a lot of people, and it isn't your fault.";
    private static final String UNKNOWN = "I can't tell for certain, so please treat it as a scam until you have checked."
        + " Use a phone number you find yourself, not one they gave you.";
    private static final String HARM_QUESTION = " Have you sent any money, or given them any details or codes?";
    private static final String TEXT_QUESTION = " Would you like me to text someone in your family, so they can help you?";
    private static final String NUMBER_QUESTION = "What is their mobile number?";
    private static final String GOODBYE = " Take care. Goodbye.";

    private static final Pattern STILL_WAITING = Pattern.compile(
        "still (on|there)|on the other (line|phone)|on hold|(he's|she's|they're|is) (waiting|holding)");
    private static final Pattern DANGER = Pattern.compile(
        "\\b(he|she|they|someone|somebody|man|woman|people)( is|'s|'re| are| standing| waiting| knocking| banging| here| now)*"
        + " (at|on|outside) (my|the) (door|doorstep|house)|threaten(ed|ing) to (hurt|kill)|hurt me|\\b(he|she|they)('ll| will)\\b.{0,20}\\b(kill|beat|stab) (me|us|my)|in danger");
    private static final Pattern DESPAIR = Pattern.compile("kill myself|end my life|suicid|don't want to live");
    private static final Pattern IS_IT_SAFE = Pattern.compile(
        "\\b(is|was|are) (it|this|that|he|she|they|my \\w+)\\b.*\\b(safe|real|genuine|legit|okay|ok|true)\\b");

    private static final Pattern REPEAT = Pattern.compile(
        "^\\W*$|^((pardon|what|eh|sorry|say again|hello)\\W*)+$"
        + "|^(can you hear me|could you hear me|(are you|is anyone|is anybody) (still )?there|i don't understand|what do you mean)\\W*$"
        + "|^(sorry\\W+)?((can|could|will|would) you (please )?(repeat|say)|what did you say|say that again"
        + "|i didn't (catch|hear))\\b");
    private static final Pattern GOING = Pattern.compile("^((ok|okay|thanks|thank you)\\W+)*(goodbye|bye)\\b|\\bi (have|need|'ve got) to go\\b(?! to\\b)");
    private static final Pattern WANTS_PERSON = Pattern.compile("(speak|talk) (to|with) (a|an|some)\\s?(real |actual )?(person|human|body|one)\\b");
    private static final Pattern RANG_BANK = Pattern.compile(
        "\\b(i|i've|we|we've)( have)?( already| just)* (rung|rang|called|phoned|spoken to|spoke to) (my|the) (real )?bank\\b");
    private static final Pattern NOTHING_GONE = Pattern.compile(
        "^(oh )?(no|nope|nah|naw|nothing|never)\\b|^not (yet|at all|a)\\b|^(i|we)( have| did|'ve)? ?(haven't|didn't|not|never)( (sent|send|given|give|paid|pay|told|tell|done|do|yet)\\b|\\W*$)");
    private static final Pattern BUT = Pattern.compile("\\bbut\\b|\\bi (gave|told|sent|paid|let|clicked|pressed)\\b");
    private static final Pattern CANCEL = Pattern.compile(
        "^((oh|actually|sorry|wait)\\W+)*(no|nope|nah|naw|stop|cancel)\\b|don't (know|want|have|bother|text|send|ring|call)|can't (find|remember)"
        + "|forget it|never mind|leave it|rather not|changed my mind|all i('ve| have)\\b");

    private static final Pattern YES_OR_NO_FIRST = Pattern.compile("^(yes|yeah|yep|aye|no|nope|nah|naw|i have|i did)\\b");

    private enum Waiting { STORY, WHAT_THEY_WANTED, HARM, WANTS_TEXT, NAME, NUMBER, NUMBER_CHECK, WANTS_RING }

    private final TextSender texts;
    private final StoryReader reader;
    private final boolean canRing;
    private final List<String> transcript = new ArrayList<>();
    private String lastSaid = GREETING;
    private Waiting waiting = Waiting.STORY;
    private String nextStep = UNKNOWN;
    private int misses;
    private String name;
    private String mobile;

    public Agent(TextSender texts) {
        this(texts, StoryReader.NONE, false);
    }

    /** canRing is true if a family member can be rung and joined to this call. */
    public Agent(TextSender texts, StoryReader reader, boolean canRing) {
        this.texts = texts;
        this.reader = reader;
        this.canRing = canRing;
    }

    public Reply hear(String said) {
        String clean = Speech.clean(said);
        boolean aboutNumber = waiting == Waiting.NUMBER || waiting == Waiting.NUMBER_CHECK;
        boolean secret = Speech.readsOutSecret(clean) && (!aboutNumber || Speech.mentionsSecret(clean));
        boolean number = !Speech.digitRuns(clean).isEmpty() && (waiting == Waiting.NAME || aboutNumber);
        transcript.add("Caller: " + (secret || number ? "[removed]" : said));

        Reply reply = answer(said, clean, secret);
        if (secret) {
            reply = new Reply(STOP + reply.text(), reply.end());
        }
        lastSaid = reply.text();
        transcript.add("Agent: " + (waiting == Waiting.NUMBER_CHECK ? "[number read back]" : reply.text()));
        return reply;
    }

    /** What has been said so far, with secrets and phone numbers left out. */
    public List<String> transcript() {
        return List.copyOf(transcript);
    }

    private Reply answer(String said, String clean, boolean secret) {
        if (DESPAIR.matcher(clean).find()) {
            return say("I'm so sorry this has happened. You matter more than any money. Please ring Samaritans now on"
                + " 116 123, free, day or night. If you might hurt yourself, ring 999.");
        }
        if (DANGER.matcher(clean).find()) {
            return say("If someone is there or you feel in danger, ring 999 now. Don't open the door or hand anything over.");
        }
        if (RANG_BANK.matcher(clean).find()) {
            nextStep = "If you used the number on your card, or 159, you've done the right thing."
                + " If you used a number they gave you, hang up and ring 159 now.";
            return finishAdvice(nextStep);
        }
        if (Harm.alreadyDone(clean)) {
            return urgent("");
        }
        if (secret) {
            return say(currentQuestion());
        }
        if (REPEAT.matcher(clean).find()) {
            return say(waiting == Waiting.NAME ? currentQuestion() : lastSaid);
        }
        if (GOING.matcher(clean).find()) {
            return new Reply("Before you go: " + nextStep + GOODBYE, true);
        }
        if (WANTS_PERSON.matcher(clean).find()) {
            return say("I'm sorry, I'm only a computer. To speak to a person at your bank, ring 159. Or I can carry on helping. "
                + currentQuestion());
        }
        if (IS_IT_SAFE.matcher(clean).find()) {
            return say("I can't promise that. Please treat it as a scam until you have checked with a number you find yourself. "
                + currentQuestion());
        }
        return switch (waiting) {
            case STORY, WHAT_THEY_WANTED -> hearStory(clean);
            case HARM -> hearHarm(clean);
            case WANTS_TEXT -> hearWantsText(clean);
            case NAME -> hearName(said, clean);
            case NUMBER -> hearNumber(clean);
            case NUMBER_CHECK -> hearNumberCheck(clean);
            case WANTS_RING -> hearWantsRing(clean);
        };
    }

    private Reply hearStory(String clean) {
        String hangUp = STILL_WAITING.matcher(clean).find()
            ? "Hang up on them now. You don't have to be polite. " : "";
        // Digits could be part of a phone or account number, spoken or written, so that story stays with the fixed rules.
        boolean longNumber = Speech.digitRuns(clean).stream().mapToInt(String::length).sum() >= 5;
        StoryReader.Reading reading = longNumber ? StoryReader.NOTHING : reader.read(clean);
        String kindWords = reading.kindWords().isEmpty() || waiting != Waiting.STORY ? "" : reading.kindWords() + " ";
        if (reading.alreadyGone()) {
            return urgent(kindWords + hangUp);
        }
        ScamType type = ScamType.of(clean).orElse(reading.type());
        if (type == null && waiting == Waiting.STORY) {
            waiting = Waiting.WHAT_THEY_WANTED;
            return say(kindWords + hangUp + currentQuestion());
        }
        nextStep = type == null ? UNKNOWN : type.nextStep;
        waiting = Waiting.HARM;
        return say(kindWords + hangUp + (type == null ? UNKNOWN : type.warning) + HARM_QUESTION);
    }

    private Reply hearHarm(String clean) {
        // Some people only get to the story now.
        if (nextStep.equals(UNKNOWN) && !YES_OR_NO_FIRST.matcher(clean).find() && ScamType.of(clean).isPresent()) {
            return hearStory(clean);
        }
        Speech.Answer answer = Speech.yesOrNo(clean);
        if (answer == Speech.Answer.YES) {
            return urgent("");
        }
        // A "no" must be about sending or sharing: "I didn't realise, I pressed it" is not a no.
        if (answer == Speech.Answer.NO && NOTHING_GONE.matcher(clean).find()
                && !BUT.matcher(clean).find()) {
            return finishAdvice("Good, you did the right thing by checking. " + nextStep);
        }
        if (++misses < 2) {
            return say("Just so I get this right, please say yes or no." + HARM_QUESTION);
        }
        return urgent("To be on the safe side: ");
    }

    private Reply urgent(String opening) {
        nextStep = URGENT;
        return finishAdvice(opening + URGENT);
    }

    private Reply finishAdvice(String advice) {
        if (!texts.available()) {
            return new Reply(advice + GOODBYE, true);
        }
        moveTo(Waiting.WANTS_TEXT);
        return say(advice + TEXT_QUESTION);
    }

    private Reply hearWantsText(String clean) {
        Speech.Answer answer = Speech.yesOrNo(clean);
        if (answer == Speech.Answer.YES) {
            moveTo(Waiting.NAME);
            return say(currentQuestion());
        }
        if (answer == Speech.Answer.UNCLEAR && ++misses < 2) {
            return say("Please say yes or no." + TEXT_QUESTION);
        }
        return noText();
    }

    private Reply hearName(String said, String clean) {
        if (CANCEL.matcher(clean).find()) {
            return noText();
        }
        // Some people give the number first. A name said with it could be either person's, so ask for the caller's.
        Optional<String> early = Speech.mobile(clean);
        if (early.isPresent()) {
            mobile = early.get();
            return ++misses < 3 ? say("I've got that number, thank you. " + currentQuestion()) : noText();
        }
        name = Speech.firstName(said).orElse(null);
        if (name == null) {
            return ++misses < 3 ? say("Sorry, I didn't catch that. " + currentQuestion()) : noText();
        }
        if (mobile != null) {
            moveTo(Waiting.NUMBER_CHECK);
            return say("Thank you, " + name + ". " + currentQuestion());
        }
        moveTo(Waiting.NUMBER);
        return say("Thank you, " + name + ". " + NUMBER_QUESTION);
    }

    private Reply hearNumber(String clean) {
        mobile = Speech.mobile(clean).orElse(null);
        if (mobile != null) {
            waiting = Waiting.NUMBER_CHECK;
            return say(currentQuestion());
        }
        if (CANCEL.matcher(clean).find() || ++misses >= 3) {
            return noText();
        }
        return say(Speech.landline(clean)
            ? "That sounds like a landline, and I can only use a UK mobile number. Do you have one for them?"
            : "Sorry, I didn't catch a full mobile number. Please say it slowly, starting with zero seven.");
    }

    private Reply hearNumberCheck(String clean) {
        Optional<String> corrected = Speech.mobile(clean).filter(number -> !number.equals(mobile));
        if (corrected.isPresent()) {
            mobile = corrected.get();
            return ++misses < 3 ? say(currentQuestion()) : noText();
        }
        Speech.Answer answer = Speech.yesOrNo(clean);
        if (answer == Speech.Answer.YES) {
            // If money has gone, the caller must ring the bank now, so don't keep them on this line.
            if (canRing && !nextStep.equals(URGENT)) {
                moveTo(Waiting.WANTS_RING);
                return say("Thank you. " + currentQuestion());
            }
            return sendText();
        }
        if (++misses >= 3) {
            return noText();
        }
        if (answer == Speech.Answer.NO) {
            waiting = Waiting.NUMBER;
            return say("Sorry about that. " + NUMBER_QUESTION);
        }
        return say("Please say yes or no. " + currentQuestion());
    }

    private Reply hearWantsRing(String clean) {
        Speech.Answer answer = Speech.yesOrNo(clean);
        if (answer == Speech.Answer.YES) {
            return new Reply("I'll ring them now. Please stay on the line.", true, new Reply.Family(name, mobile));
        }
        if (answer == Speech.Answer.UNCLEAR && ++misses < 2) {
            return say("Please say yes or no. " + currentQuestion());
        }
        return sendText();
    }

    private Reply sendText() {
        boolean sent = texts.send(mobile, familyText(name));
        return new Reply((sent ? "I've sent the text." : "I'm sorry, I couldn't send the text. Please ring them yourself.")
            + GOODBYE, true);
    }

    static String familyText(String name) {
        return "Scam Check, an automated helpline: " + name
            + " may have had a scam call and would like your help. Please ring them on the number you already have for them.";
    }

    private Reply noText() {
        return new Reply("That's fine, I won't send a text. If you can, ring someone you trust and tell them what happened."
            + GOODBYE, true);
    }

    private void moveTo(Waiting next) {
        waiting = next;
        misses = 0;
    }

    private String currentQuestion() {
        return switch (waiting) {
            case STORY -> "What did they say to you?";
            case WHAT_THEY_WANTED -> "Did they ask you for money, a code, your card, or to do something on your computer?";
            case HARM -> HARM_QUESTION.strip();
            case WANTS_TEXT -> TEXT_QUESTION.strip();
            case NAME -> "What is your first name, so they know who it's from?";
            case NUMBER -> NUMBER_QUESTION;
            case NUMBER_CHECK -> "I heard " + spoken(mobile) + ". Is that right?";
            case WANTS_RING -> "Shall I ring them now and put them on the line with you? If not, I'll send the text.";
        };
    }

    private static String spoken(String mobile) {
        return String.join(", ", spaced(mobile.substring(0, 5)), spaced(mobile.substring(5, 8)), spaced(mobile.substring(8)));
    }

    private static String spaced(String digits) {
        return String.join(" ", digits.split(""));
    }

    private static Reply say(String text) {
        return new Reply(text, false);
    }
}
