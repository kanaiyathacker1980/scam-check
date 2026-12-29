package scamcheck;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

/** Makes sense of transcribed speech: yes or no, spoken numbers, and secrets being read out. */
final class Speech {

    private static final Pattern FILLER = Pattern.compile("^((well|um|uh|er|erm|so|and|(yeah|yes)[ ,]+so)\\b[ ,.]*)+");
    private static final Pattern UNSURE = Pattern.compile("\\b(don't know|not sure|might|maybe|perhaps|can't remember)\\b");
    private static final Pattern FIRM_YES = Pattern.compile(
        "\\b(yes|yeah|yep|aye|i have(?! (not|to)\\b)|i did(?! not\\b)|afraid so|i think so)\\b");
    private static final Pattern SOFT_YES = Pattern.compile("\\b(sure|ok|okay|please|correct|that's right|it is|go on|unfortunately)\\b");
    private static final Pattern NO = Pattern.compile(
        "\\b(no|nope|nah|naw|not|nothing|never|don't|didn't|haven't|won't|can't|isn't|wrong)\\b");

    private static final Pattern MONEY = Pattern.compile(
        "£\\s?[\\d,.]+|\\b[\\d,.]+\\s*(pounds|quid|pence|thousand|hundred|euros|dollars|k)\\b");
    private static final Pattern SECRET_WORD = Pattern.compile(
        "\\b(pin|code|passcode|password|card|cvv|sort code|account number|security)\\b");
    private static final Pattern PASSWORD_READ_OUT = Pattern.compile(
        "\\bmy (pin|password|passcode)( number)? is (?!(not|out|wrong|old|expired|at|no|being|been|safe|compromised)\\b)\\S+");
    private static final Pattern NOT_A_NAME = Pattern.compile(
        "(?i)^(actually|wait|hang on|no|nope|nah|naw|yep|yeah|aye|don't|don’t|please|thanks|thank|what|why|who|how|when|where|sorry|pardon|hello|yes|ok|okay|i|it|the|you|do|can|is|are|my|they|he|she|her|his|their|number)\\b");
    private static final Pattern YEAR = Pattern.compile("(19|20)\\d\\d");

    /** "Nine hundred one two three" in a phone number means 900123. */
    private static final Pattern HUNDRED = Pattern.compile(
        "\\b(one|two|three|four|five|six|seven|eight|nine|[1-9]) hundred( and)?\\b");

    private static final Map<String, String> DIGITS = Map.ofEntries(
        Map.entry("oh", "0"), Map.entry("o", "0"), Map.entry("zero", "0"), Map.entry("nought", "0"),
        Map.entry("one", "1"), Map.entry("two", "2"), Map.entry("three", "3"), Map.entry("four", "4"),
        Map.entry("five", "5"), Map.entry("six", "6"), Map.entry("seven", "7"), Map.entry("eight", "8"),
        Map.entry("nine", "9"));

    private Speech() {
    }

    static String clean(String said) {
        return said.toLowerCase(Locale.UK).replace('’', '\'').strip().transform(text -> FILLER.matcher(text).replaceFirst(""));
    }

    enum Answer { YES, NO, UNCLEAR }

    /** Mixed answers such as "yes, but it's wrong" are unclear, so the agent asks again instead of guessing. */
    static Answer yesOrNo(String clean) {
        boolean no = NO.matcher(clean).find();
        boolean firmYes = FIRM_YES.matcher(clean).find();
        if (UNSURE.matcher(clean).find() || (no && firmYes)) {
            return Answer.UNCLEAR;
        }
        if (no) {
            return Answer.NO;
        }
        return firmYes || SOFT_YES.matcher(clean).find() ? Answer.YES : Answer.UNCLEAR;
    }

    static boolean mentionsSecret(String clean) {
        return SECRET_WORD.matcher(clean).find();
    }

    /** True if the caller seems to be reading out a PIN, password, code or card number. */
    static boolean readsOutSecret(String clean) {
        if (PASSWORD_READ_OUT.matcher(clean).find()) {
            return true;
        }
        String withoutMoney = MONEY.matcher(clean).replaceAll(" money ");
        boolean secretWord = mentionsSecret(clean);
        boolean littleElse = clean.split("\\s+").length <= 6;
        for (String run : digitRuns(withoutMoney)) {
            if (secretWord && run.length() >= 3 && !run.equals("159")) {
                return true;
            }
            boolean phoneNumber = run.startsWith("0") && (run.length() == 10 || run.length() == 11);
            if (run.length() >= 5 && !phoneNumber) {
                return true;
            }
            if (run.length() == 4 && littleElse && !YEAR.matcher(run).matches()) {
                return true;
            }
        }
        return false;
    }

    /** A UK mobile number as 07 and nine digits, if that is what was said. */
    static Optional<String> mobile(String clean) {
        return digitRuns(HUNDRED.matcher(clean).replaceAll("$1 zero zero")).stream()
            .map(run -> run.startsWith("447") ? "0" + run.substring(2) : run)
            .filter(run -> run.matches("07\\d{9}"))
            .findFirst();
    }

    static boolean landline(String clean) {
        return digitRuns(clean).stream().anyMatch(run -> run.matches("0[1238]\\d{8,9}"));
    }

    /** Joins neighbouring digits, spoken or written: "oh double seven 12" becomes "07712". */
    static List<String> digitRuns(String clean) {
        List<String> runs = new ArrayList<>();
        StringBuilder run = new StringBuilder();
        int repeat = 1;
        for (String word : clean.split("[^a-z0-9']+")) {
            String digits = word.matches("\\d+") ? word : DIGITS.get(word);
            if (digits != null) {
                run.append(digits.repeat(repeat));
                repeat = 1;
            } else if (word.equals("double") || word.equals("triple")) {
                repeat = word.equals("double") ? 2 : 3;
            } else {
                if (!run.isEmpty()) {
                    runs.add(run.toString());
                    run.setLength(0);
                }
                repeat = 1;
            }
        }
        if (!run.isEmpty()) {
            runs.add(run.toString());
        }
        return runs;
    }

    /** "It's Margaret" becomes "Margaret". Letters only, because it goes into a text message. */
    static Optional<String> firstName(String said) {
        String name = said.strip().replaceFirst("(?i)^(well |yes |oh |hello )*(my name is|my name's|it's|it’s|it is|i'm|i’m|i am|this is|call me)\\s+", "");
        if (NOT_A_NAME.matcher(name).find()) {
            return Optional.empty();
        }
        String first = name.split("[^\\p{L}'’-]+")[0];
        if (first.length() < 2 || first.length() > 20) {
            return Optional.empty();
        }
        return Optional.of(first.substring(0, 1).toUpperCase(Locale.UK) + first.substring(1));
    }
}
