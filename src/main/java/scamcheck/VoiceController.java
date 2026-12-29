package scamcheck;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.util.HtmlUtils;

/** Tells Twilio what to do with a call. Every request here has already been checked by {@link TwilioRequestCheck}. */
@RestController
@RequestMapping(path = "/voice", produces = MediaType.APPLICATION_XML_VALUE)
class VoiceController {

    private static final Logger log = LoggerFactory.getLogger(VoiceController.class);
    private static final String HANG_UP = "<Hangup/>";

    private final Settings settings;
    private final Limits limits;
    private final FamilyCalls families;
    private final TextSender texts;

    VoiceController(Settings settings, Limits limits, FamilyCalls families, TextSender texts) {
        this.settings = settings;
        this.limits = limits;
        this.families = families;
        this.texts = texts;
    }

    @PostMapping
    String answer() {
        if (!limits.takeCall()) {
            log.warn("A call was turned away: the daily limit was reached");
            return response(say("Sorry, Scam Check is too busy to talk now. If you are worried about a call or a payment,"
                + " hang up and ring 159 to reach your bank.") + HANG_UP);
        }
        String relay = settings.publicUrl().replaceFirst("^http", "ws") + "/relay";
        return response("<Connect action=\"/voice/after\"><ConversationRelay url=\"" + escape(relay) + "\" welcomeGreeting=\""
            + escape(Agent.GREETING) + "\" language=\"en-GB\" ignoreBackchannel=\"true\" echoPromptFiltering=\"true\""
            + " hints=\"HMRC,AnyDesk,TeamViewer,WhatsApp,one five nine\"/></Connect>");
    }

    /** The conversation has ended. Ring the family member if the caller asked for that. */
    @PostMapping("/after")
    String after(@RequestParam("CallSid") String call, @RequestParam("To") String ourNumber) {
        Reply.Family family = families.get(call);
        if (family == null) {
            return response(HANG_UP);
        }
        if (!limits.takeFamilyContact()) {
            return response(textInstead(call, family));
        }
        return response("<Dial timeout=\"25\" timeLimit=\"900\" answerOnBridge=\"true\" callerId=\"" + escape(ourNumber)
            + "\" action=\"/voice/family-done\"><Number url=\"/voice/family-check/" + escape(call) + "\">"
            + TwilioTexts.international(family.mobile()) + "</Number></Dial>");
    }

    /** Heard only by the family member. An answering machine cannot press 1, so it never joins. */
    @PostMapping("/family-check/{call}")
    String familyCheck(@PathVariable String call) {
        Reply.Family family = families.get(call);
        if (family == null) {
            return response(HANG_UP);
        }
        return response("<Gather numDigits=\"1\" timeout=\"10\" action=\"/voice/family-join/" + escape(call) + "\">"
            + say("Hello, this is Scam Check, an automated helpline. " + family.caller()
                + " may have had a scam call, and asked me to ring you. Press 1 to talk to them now.")
            + "</Gather>" + HANG_UP);
    }

    @PostMapping("/family-join/{call}")
    String familyJoin(@PathVariable String call, @RequestParam("Digits") String key) {
        if (!key.equals("1")) {
            return response(HANG_UP);
        }
        families.join(call);
        return response("");
    }

    @PostMapping("/family-done")
    String familyDone(@RequestParam("CallSid") String call) {
        Reply.Family family = families.get(call);
        if (family == null || families.hasJoined(call)) {
            families.forget(call);
            return response(HANG_UP);
        }
        return response(textInstead(call, family));
    }

    private String textInstead(String call, Reply.Family family) {
        families.forget(call);
        boolean sent = texts.send(family.mobile(), Agent.familyText(family.caller()));
        return say(sent ? "I couldn't reach them, so I've sent them a text. Take care. Goodbye."
            : "I'm sorry, I couldn't reach them or send a text. Please ring them yourself. Take care. Goodbye.") + HANG_UP;
    }

    private static String say(String words) {
        return "<Say language=\"en-GB\">" + escape(words) + "</Say>";
    }

    private static String response(String inside) {
        return "<?xml version=\"1.0\" encoding=\"UTF-8\"?><Response>" + inside + "</Response>";
    }

    private static String escape(String text) {
        return HtmlUtils.htmlEscapeDecimal(text);
    }
}
