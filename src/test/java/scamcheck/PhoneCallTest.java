package scamcheck;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.WebSocket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Plays the part of Twilio against the running program. Nobody is rung and nothing is sent. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
    "scamcheck.public-url=https://scam.test", "scamcheck.twilio-token=test-token", "scamcheck.model-key=", "scamcheck.model=",
    "scamcheck.letters-a-second=2000", "scamcheck.silence-seconds=2", "scamcheck.calls-a-day=1000", "scamcheck.family-contacts-a-day=1000"})
class PhoneCallTest {

    private static final String US = "+441310000000";

    @Value("${local.server.port}")
    private int port;
    @Autowired
    private PretendTexts texts;
    private final HttpClient http = HttpClient.newHttpClient();
    private final JsonMapper json = new JsonMapper();
    private final TwilioSignature signature = new TwilioSignature("test-token");
    private final String call = "CA" + UUID.randomUUID().toString().replace("-", "");

    @BeforeEach
    void reset() {
        texts.sent.clear();
        texts.works = true;
    }

    @Test
    void answersWithTheGreetingAndASecureConversation() throws Exception {
        String answer = twilioPosts("/voice", Map.of("CallSid", call, "To", US)).body();

        assertThat(answer).contains("url=\"wss://scam.test/relay\"").contains("Hello, this is Scam Check").contains("language=\"en-GB\"");
    }

    @Test
    void turnsAwayAnythingNotSignedByTwilio() throws Exception {
        assertThat(post("/voice", Map.of("CallSid", call), "wrong").statusCode()).isEqualTo(403);
        assertThat(post("/voice/family-check/" + call, Map.of(), "").statusCode()).isEqualTo(403);
        assertThatThrownBy(() -> new Line("wrong")).hasCauseInstanceOf(java.net.http.WebSocketHandshakeException.class);
    }

    @Test
    void practiceIsOffOnTheLiveLine() throws Exception {
        assertThat(post("/practice", Map.of(), "").statusCode()).isEqualTo(404);
    }

    @Test
    void wholeCallThatBringsTheFamilyIn() throws Exception {
        askForTheFamily();

        String dial = twilioPosts("/voice/after", Map.of("CallSid", call, "To", US)).body();
        assertThat(dial).contains(">+447700900123<").contains("callerId=\"" + US + "\"").contains("/voice/family-check/" + call);
        String check = twilioPosts("/voice/family-check/" + call, Map.of()).body();
        assertThat(check).contains("automated").contains("Margaret").contains("Press 1").endsWith("</Gather><Hangup/></Response>");
        assertThat(twilioPosts("/voice/family-join/" + call, Map.of("Digits", "1")).body()).doesNotContain("Hangup");

        assertThat(twilioPosts("/voice/family-done", Map.of("CallSid", call)).body()).doesNotContain("Say");
        assertThat(texts.sent).isEmpty();
    }

    @Test
    void textsTheFamilyWhenNobodyPressesOne() throws Exception {
        askForTheFamily();
        twilioPosts("/voice/after", Map.of("CallSid", call, "To", US));

        assertThat(twilioPosts("/voice/family-done", Map.of("CallSid", call)).body()).contains("sent them a text");
        assertThat(texts.sent).singleElement().asString().startsWith("07700900123").contains("Margaret");
    }

    @Test
    void isHonestWhenNeitherTheCallNorTheTextWorks() throws Exception {
        askForTheFamily();
        twilioPosts("/voice/after", Map.of("CallSid", call, "To", US));
        texts.works = false;

        assertThat(twilioPosts("/voice/family-done", Map.of("CallSid", call)).body()).contains("reach them or send a text");
    }

    @Test
    void ringsNobodyUnlessTheCallerAsked() throws Exception {
        assertThat(twilioPosts("/voice/after", Map.of("CallSid", call, "To", US)).body()).contains("Hangup").doesNotContain("Dial");
        assertThat(twilioPosts("/voice/family-check/" + call, Map.of()).body()).doesNotContain("Say");
    }

    @Test
    void ignoresHalfFinishedSentences() throws Exception {
        try (Line line = new Line()) {
            line.send(Map.of("type", "prompt", "voicePrompt", "I already paid", "last", false));
            line.says("My bank rang and said move my money to a safe account");
            assertThat(line.hears()).contains("safe account").contains("Have you sent any money");
        }
    }

    @Test
    void checksOnASilentCallerThenSaysGoodbye() throws Exception {
        try (Line line = new Line()) {
            assertThat(line.hears()).contains("still there");
            assertThat(line.hears()).contains("goodbye").contains("159");
            assertThat(line.next().path("type").asString()).isEqualTo("end");
        }
    }

    private void askForTheFamily() throws Exception {
        try (Line line = new Line()) {
            for (String said : List.of("My bank said move my money to a safe account", "No", "Yes please", "It's Margaret",
                    "07700 900123", "Yes that's right")) {
                line.says(said);
                assertThat(line.hears()).isNotBlank();
            }
            line.says("Yes please");
            assertThat(line.hears()).contains("I'll ring them now");
            assertThat(line.next().path("type").asString()).isEqualTo("end");
        }
    }

    private HttpResponse<String> twilioPosts(String path, Map<String, String> fields) throws Exception {
        HttpResponse<String> response = post(path, fields, signature.sign("https://scam.test" + path, fields));
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.headers().firstValue("Content-Type")).hasValueSatisfying(type -> assertThat(type).startsWith("application/xml"));
        javax.xml.parsers.DocumentBuilderFactory.newInstance().newDocumentBuilder()
            .parse(new java.io.ByteArrayInputStream(response.body().getBytes(StandardCharsets.UTF_8)));
        return response;
    }

    private HttpResponse<String> post(String path, Map<String, String> fields, String signed) throws Exception {
        String form = fields.entrySet().stream()
            .map(field -> field.getKey() + "=" + URLEncoder.encode(field.getValue(), StandardCharsets.UTF_8)).collect(Collectors.joining("&"));
        return http.send(HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
            .header("Content-Type", "application/x-www-form-urlencoded").header("X-Twilio-Signature", signed)
            .POST(HttpRequest.BodyPublishers.ofString(form)).build(), HttpResponse.BodyHandlers.ofString());
    }

    /** One pretend phone line. */
    private class Line implements WebSocket.Listener, AutoCloseable {
        private final BlockingQueue<String> messages = new LinkedBlockingQueue<>();
        private final StringBuilder part = new StringBuilder();
        private final WebSocket socket;

        Line() {
            this(signature.sign("wss://scam.test/relay", Map.of()));
        }

        Line(String signed) {
            socket = http.newWebSocketBuilder().header("X-Twilio-Signature", signed)
                .buildAsync(URI.create("ws://127.0.0.1:" + port + "/relay"), this).join();
            send(Map.of("type", "setup", "sessionId", "VX1", "callSid", call));
        }

        void says(String words) {
            send(Map.of("type", "prompt", "voicePrompt", words, "lang", "en-GB", "last", true));
        }

        void send(Map<String, Object> message) {
            socket.sendText(json.writeValueAsString(message), true).join();
        }

        String hears() throws Exception {
            JsonNode message = next();
            assertThat(message.path("type").asString()).isEqualTo("text");
            assertThat(message.path("last").asBoolean()).isTrue();
            return message.path("token").asString();
        }

        JsonNode next() throws Exception {
            String message = messages.poll(5, TimeUnit.SECONDS);
            assertThat(message).as("a message within 5 seconds").isNotNull();
            return json.readTree(message);
        }

        @Override
        public CompletionStage<?> onText(WebSocket from, CharSequence data, boolean last) {
            part.append(data);
            if (last) {
                messages.add(part.toString());
                part.setLength(0);
            }
            from.request(1);
            return null;
        }

        @Override
        public void close() {
            socket.abort();
        }
    }

    @TestConfiguration
    static class Pretend {
        @Bean
        @Primary
        PretendTexts pretendTexts() {
            return new PretendTexts();
        }
    }

    static class PretendTexts implements TextSender {
        final List<String> sent = new ArrayList<>();
        boolean works = true;

        @Override
        public boolean available() {
            return true;
        }

        @Override
        public boolean send(String mobile, String message) {
            if (works) {
                sent.add(mobile + ": " + message);
            }
            return works;
        }
    }
}
