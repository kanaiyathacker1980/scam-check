package scamcheck;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Sends real texts, to UK mobiles only and within the daily limit. */
class TwilioTexts implements TextSender {

    private static final Logger log = LoggerFactory.getLogger(TwilioTexts.class);

    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    private final Settings settings;
    private final Limits limits;

    TwilioTexts(Settings settings, Limits limits) {
        this.settings = settings;
        this.limits = limits;
    }

    @Override
    public boolean available() {
        return !settings.twilioAccount().isBlank() && !settings.twilioToken().isBlank()
            && !settings.twilioNumber().isBlank() && limits.familyContactsLeft();
    }

    @Override
    public boolean send(String mobile, String message) {
        if (!mobile.matches("07\\d{9}") || !limits.takeFamilyContact()) {
            log.warn("A text was refused: not a UK mobile, or the daily limit was reached");
            return false;
        }
        String form = "To=" + encode(international(mobile)) + "&From=" + encode(settings.twilioNumber()) + "&Body=" + encode(message);
        String login = settings.twilioAccount() + ":" + settings.twilioToken();
        HttpRequest request = HttpRequest.newBuilder(
                URI.create("https://api.twilio.com/2010-04-01/Accounts/" + settings.twilioAccount() + "/Messages.json"))
            .timeout(Duration.ofSeconds(8))
            .header("Authorization", "Basic " + Base64.getEncoder().encodeToString(login.getBytes(StandardCharsets.UTF_8)))
            .header("Content-Type", "application/x-www-form-urlencoded")
            .POST(HttpRequest.BodyPublishers.ofString(form)).build();
        try {
            int status = http.send(request, HttpResponse.BodyHandlers.discarding()).statusCode();
            if (status != 201) {
                log.warn("Twilio refused a text with status {}", status);
            }
            return status == 201;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        } catch (Exception e) {
            log.warn("A text could not be sent ({})", e.getClass().getSimpleName());
            return false;
        }
    }

    static String international(String mobile) {
        return "+44" + mobile.substring(1);
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
