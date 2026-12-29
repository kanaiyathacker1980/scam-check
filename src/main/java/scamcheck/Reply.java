package scamcheck;

/** What the agent says next, whether the call ends after it, and who to ring and join in, if anyone. */
public record Reply(String text, boolean end, Family ring) {

    /** caller is the first name of the person who rang us. */
    public record Family(String caller, String mobile) {
    }

    public Reply(String text, boolean end) {
        this(text, end, null);
    }
}
