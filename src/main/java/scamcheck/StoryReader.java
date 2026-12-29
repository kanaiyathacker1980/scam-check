package scamcheck;

import java.util.regex.Pattern;

/** A second opinion on the caller's story. It can only make the advice more careful, never less. */
public interface StoryReader {

    Reading NOTHING = new Reading(null, false, "");
    StoryReader NONE = story -> NOTHING;

    /** Returns NOTHING if it cannot tell or does not answer in time. */
    Reading read(String story);

    /** type may be null. kindWords is one short sentence, or empty. */
    record Reading(ScamType type, boolean alreadyGone, String kindWords) {

        private static final Pattern NOT_ALLOWED = Pattern.compile("(?i)[\\d?:/@<>{}\\[\\]\\n]"
            + "|\\b(safe|safely|genuine|real|legit\\w*|trust\\w*|fine|okay|ok|harmless|normal|not a scam|don't worry|no need"
            + "|pin|code|passcode|password|card|account|send|pay|give|tell|call|ring|press|click|download|install|bank|police)\\b");

        public Reading {
            kindWords = kindWords == null ? "" : kindWords.strip().replace('\u2019', '\'');
            if (kindWords.length() > 120 || NOT_ALLOWED.matcher(kindWords).find()) {
                kindWords = "";
            }
        }
    }
}
