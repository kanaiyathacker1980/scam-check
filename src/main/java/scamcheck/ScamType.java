package scamcheck;

import java.util.Arrays;
import java.util.Optional;
import java.util.regex.Pattern;

/** Scams the agent recognises, most dangerous first. The first match wins. */
enum ScamType {

    COURIER("courier|(collect|pick|hand over).{0,20}(card(?! (details|number))|cash)",
        "The police and your bank will never send someone to collect your card or cash. That is a scam.",
        Step.BANK),
    OVERPAID("too much\\b.*\\bback|overpaid|(sent|paid) me\\b.*by mistake",
        "Asking you to send back money that was paid by mistake is a common scam.",
        "Don't send anything back yourself. Ring your bank on 159 and ask them to check."),
    SAFE_ACCOUNT("safe account|new account|(move|transfer).*(money|savings)|(money|savings).*at risk",
        "A real bank will never ask you to move your money to a safe account. That is a scam.",
        Step.BANK),
    REMOTE("screen|anydesk|teamviewer|remote|microsoft|virus|(control of|access to|into|onto|in) my (computer|laptop|phone)|install|download",
        "Real companies don't ring you out of the blue and ask for control of your computer. That is a scam.",
        "Hang up, and don't install anything they told you to."),
    GIFT_CARD("gift card|voucher|itunes",
        "No real company or government office asks to be paid in gift cards. That is a scam.",
        "Don't buy any cards, and don't read out any numbers from them."),
    CODE("\\b(code|passcode|pin|password)\\b",
        "Never share a code, PIN or password with anyone, even your bank. Someone who asks for one is trying to get into your account.",
        Step.BANK),
    BLACKMAIL("(send|share|post|leak)\\b.{0,20}\\bmy (\\w+ )?(pictures|photos|videos?)|blackmail",
        "Threatening to share your pictures unless you pay is blackmail, and it happens to a lot of people.",
        "Don't pay and don't reply. Keep the messages, and ring the police on 101."),
    FAMILY("(hi|hello) (mum|dad|gran|nan)|lost (my|his|her|their) phone|(son|daughter|grandson|granddaughter).*(money|new number|whatsapp)",
        "Pretending to be your child, or a relative in trouble, is a very common scam.",
        "Don't reply. Ring them on the number you already have for them."),
    REFUND("(tax|hmrc|council).{0,30}(refund|rebate)|\\b(owed|due) (a|my) (refund|rebate)",
        "Being offered a refund out of the blue is a very common scam.",
        "Don't give any details. If you want to check, use the phone number on an official letter or website, not one they gave you."),
    OFFICIAL("hmrc|\\btax\\b|arrest|warrant|\\ba fine\\b|national insurance|\\bpolice\\b",
        "HMRC and the police don't ring up and threaten to arrest you unless you pay. That is a scam.",
        "Hang up. If you want to check, use the phone number on an official letter or website, not one they gave you."),
    THREAT("cut off|cut me off|disconnect|bailiff",
        "Threatening to cut you off unless you pay at once is a very common scam.",
        "Don't pay on that call. Ring the company on the number on your bill."),
    DELIVERY("parcel|package|delivery|royal mail|evri|customs",
        "Messages asking for a small delivery fee are a very common scam. Please don't use the link.",
        "Go to the delivery company's own website yourself. You can forward the message to 7726, which is free."),
    CHARGE("\\bamazon\\b|subscription|account (was|has been|will be) charged",
        "Being told about a charge or an order you don't recognise is a very common scam.",
        "Don't ring them back or use their link. Look at your account yourself, in the app or on the website you normally use."),
    INVESTMENT("(move|transfer|release|unlock)\\b.{0,20}\\bpension|invest|crypto|bitcoin|guaranteed return",
        "An investment that promises quick or certain profit is very likely to be a scam.",
        "Don't send anything. Talk to someone you trust before you do anything else."),
    PRIZE("lottery|prize|\\b(you've|you|i've|i'd|i) won\\b(?!')|inheritance",
        "Being told you have won a prize you never entered for is a very common scam.",
        "Don't pay a fee or give any details to claim it."),
    ROMANCE("(met|talking to|chatting).*online|dating",
        "Someone you have never met in person asking for money is a very common scam, however kind they seem.",
        "Don't send anything, and talk to someone you trust about it."),
    BANK("\\bbank\\b|fraud (team|department)",
        "Scammers often pretend to be your bank, and they can make the real number show on your phone.",
        Step.BANK);

    final String warning;
    final String nextStep;
    private final Pattern signs;

    ScamType(String signs, String warning, String nextStep) {
        this.signs = Pattern.compile(signs);
        this.warning = warning;
        this.nextStep = nextStep;
    }

    static Optional<ScamType> of(String clean) {
        return Arrays.stream(values()).filter(type -> type.signs.matcher(clean).find()).findFirst();
    }

    /** Held separately because an enum constant cannot use the enum's own static fields. */
    static final class Step {
        static final String BANK = "Hang up, then ring 159. That takes you to your real bank."
            + " If 159 doesn't work, use the number on the back of your card.";

        private Step() {
        }
    }
}
