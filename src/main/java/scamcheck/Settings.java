package scamcheck;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("scamcheck")
record Settings(String publicUrl, String twilioAccount, String twilioToken, String twilioNumber,
        int callsADay, int familyContactsADay, int lettersASecond, int silenceSeconds, int longestCallMinutes,
        String modelKey, String modelUrl, String model) {

    Settings {
        if (!publicUrl.isBlank() && twilioToken.isBlank()) {
            throw new IllegalArgumentException("PUBLIC_URL is set but TWILIO_AUTH_TOKEN is not, so calls could not be checked");
        }
        if (modelKey.isBlank() != model.isBlank()) {
            throw new IllegalArgumentException("Set both NEBIUS_API_KEY and NEBIUS_MODEL, or neither");
        }
    }

    boolean live() {
        return !publicUrl.isBlank();
    }
}
