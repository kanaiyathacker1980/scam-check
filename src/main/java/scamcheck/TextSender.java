package scamcheck;

/** Sends a text message to a family member. */
public interface TextSender {

    /** False when texts cannot be sent, so the agent does not offer one. */
    boolean available();

    /** Returns true only if the message was accepted for sending. */
    boolean send(String mobile, String message);
}
