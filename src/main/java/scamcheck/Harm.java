package scamcheck;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Works out whether the caller has already sent money, given away details or let someone in. */
final class Harm {

    private static final Pattern CLAUSE = Pattern.compile("[.,;!?]|\\b(?:but|and|then|so)\\b");
    private static final Pattern MONEY = Pattern.compile(
        "\\b(sent|paid|transferred|topped up(?! my (phone|mobile)))\\b|\\bmoved\\b(?=.*(money|savings|£|pounds|\\bit\\b))");
    private static final Pattern DETAILS = Pattern.compile(
        "\\b(gave|given|told|read|shared|entered|typed|put)\\b(?=.*\\b(code|pin|passcode|password|card|details|account|numbers?)\\b)"
        + "|\\bread (it|them|that) (out|back|to)\\b|\\bgave (him|her|them) (it|that|one)\\b");
    private static final Pattern ACCESS = Pattern.compile(
        "\\b(installed|downloaded|let (him|her|them) (in|on|into|onto))\\b");

    /** Money that has left the account, whoever moved it. */
    private static final Pattern MONEY_GONE = Pattern.compile(
        "\\b(took|taken|gone|missing|stolen|stole|disappeared)\\b.*\\b(account|savings|money)\\b"
        + "|\\b(savings|money|pounds)\\b.*\\b(gone|missing|taken|stolen|disappeared)\\b"
        + "|\\b(took|taken|stole|stolen|lost) (nearly |almost )?(everything|the lot|all of it|(all )?my (life )?savings)\\b"
        + "|\\bcleaned (me|us) out\\b"
        + "|\\bemptied (it|my|our)\\b|\\bemptied\\b.*\\baccount\\b"
        + "|\\bhad\\b.*\\b(pounds|quid|grand|thousand|hundred) off (me|us)\\b"
        + "|\\b(they've|he's|she's|they have|he has|she has) got my\\b.*\\b(card|details|pin|password|code|money)\\b"
        + "|\\b(got|made|tricked) (me|us) (to pay|to send|to transfer|pay|send|transfer|into (paying|sending|transferring))\\b");
    private static final Pattern GONE_ACROSS_COMMAS = Pattern.compile(
        "(?<!\\bno )(?<!\\bnone of my )\\b(savings|money)\\b(\\W+(all|of|it|it's|every|penny|the|lot))*\\W+(gone|missing|taken|stolen)\\b"
        + "|\\b(bought|ordered|paid)\\b.*\\bnever (came|arrived|turned up|showed up)\\b");
    private static final Pattern NOTHING_GONE = Pattern.compile("\\b(no|not|nothing|hasn't|haven't|never)\\b|\\b(nearly|almost|could have|could've|would have|would've) (lost|taken|took|stolen)\\b");

    private static final Pattern CALLER = Pattern.compile("\\b(i|i've|we|we've|my (wife|husband|mum|dad|mother|father))\\b");
    private static final Pattern SOMEONE_ELSE = Pattern.compile(
        "\\b(he|he's|she|she's|they|they've|it(?=\\s+(says|said|wants|wanted|asks|asked|told|took|sent|read))|someone|somebody|who|bank|police|man|woman|lady)\\b");
    private static final Pattern NOT_DONE = Pattern.compile(
        "\\b(not|never|nearly|almost|haven't|hasn't|didn't|don't|without|if)\\b");
    private static final Pattern DONE_TO_THEM = Pattern.compile("\\b(was|were|been|being|got|get)\\s+$");
    private static final Pattern HARMLESS_OBJECT = Pattern.compile("^\\s+(me|us)\\b|\\b(nothing|text|message|email|reply)\\b");

    private Harm() {
    }

    static boolean alreadyDone(String clean) {
        // "My savings, all of it, it's gone" only makes sense as a whole.
        if (GONE_ACROSS_COMMAS.matcher(clean).find()) {
            return true;
        }
        boolean callerDidIt = true;
        for (String clause : CLAUSE.split(clean)) {
            if (MONEY_GONE.matcher(clause).find() && !NOTHING_GONE.matcher(clause).find()) {
                return true;
            }
            for (Pattern action : new Pattern[] {MONEY, DETAILS, ACCESS}) {
                Matcher done = action.matcher(clause);
                if (done.find() && callerIsSubject(clause.substring(0, done.start()), callerDidIt)
                        && !NOT_DONE.matcher(clause.substring(0, done.start())).find()
                        && !DONE_TO_THEM.matcher(clause.substring(0, done.start())).find()
                        && !HARMLESS_OBJECT.matcher(clause.substring(done.end())).find()) {
                    return true;
                }
            }
            callerDidIt = callerIsSubject(clause, callerDidIt);
        }
        return false;
    }

    /** "I opened the app and sent it": the second half has no subject, so it keeps the first one. */
    private static boolean callerIsSubject(String words, boolean before) {
        int caller = lastMatch(CALLER, words);
        int other = lastMatch(SOMEONE_ELSE, words);
        return caller == other ? before : caller > other;
    }

    private static int lastMatch(Pattern pattern, String words) {
        int last = -1;
        Matcher matcher = pattern.matcher(words);
        while (matcher.find()) {
            last = matcher.start();
        }
        return last;
    }
}
