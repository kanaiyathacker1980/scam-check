package scamcheck;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;

import org.junit.jupiter.api.Test;

class TwilioSignatureTest {

    /** The example used in the tests of Twilio's own Java library. */
    @Test
    void agreesWithTwiliosOwnExample() {
        Map<String, String> fields = Map.of("CallSid", "CA1234567890ABCDE", "Caller", "+14158675309", "Digits", "1234",
            "From", "+14158675309", "To", "+18005551212");

        assertThat(new TwilioSignature("12345").matches("https://mycompany.com/myapp.php?foo=1&bar=2", fields,
            "RSOYDt4T1cUTdK1PDd93/VVr8B8=")).isTrue();
    }

    @Test
    void refusesEverythingWithoutAToken() {
        assertThat(new TwilioSignature("").matches("https://a.test", Map.of(), "anything")).isFalse();
    }
}
