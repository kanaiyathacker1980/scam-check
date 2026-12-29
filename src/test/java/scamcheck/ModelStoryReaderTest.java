package scamcheck;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.sun.net.httpserver.HttpServer;

/** Uses a pretend model on this computer, so it needs no key and costs nothing. */
class ModelStoryReaderTest {

    private final AtomicReference<String> asked = new AtomicReference<>();
    private HttpServer server;
    private volatile int status = 200;
    private volatile String content = "";
    private volatile long delay;

    @BeforeEach
    void start() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            asked.set(exchange.getRequestHeaders().getFirst("Authorization") + " " + new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            try {
                Thread.sleep(delay);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            byte[] body = ("{\"choices\":[{\"message\":{\"content\":\"" + content.replace("\"", "\\\"") + "\"}}]}").getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(status, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    @Test
    void readsTheAnswer() {
        content = "{\"scam\": \"ROMANCE\", \"gone\": true, \"kind\": \"That must hurt.\"}";

        assertThat(read()).isEqualTo(new StoryReader.Reading(ScamType.ROMANCE, true, "That must hurt."));
        assertThat(asked.get()).startsWith("Bearer test-key").contains("test-model").contains("he loves me").contains("ROMANCE");
    }

    @Test
    void ignoresAScamThatIsNotOnTheList() {
        content = "{\"scam\": \"ALIENS\", \"gone\": false, \"kind\": \"\"}";
        assertThat(read()).isEqualTo(StoryReader.NOTHING);
    }

    @Test
    void saysNothingWhenTheAnswerIsNotJson() {
        content = "Sure! Here you go";
        assertThat(read()).isEqualTo(StoryReader.NOTHING);
    }

    @Test
    void saysNothingWhenTheModelIsBroken() {
        status = 500;
        assertThat(read()).isEqualTo(StoryReader.NOTHING);
    }

    @Test
    void doesNotKeepTheCallerWaiting() {
        content = "{\"scam\": \"ROMANCE\", \"gone\": true, \"kind\": \"\"}";
        delay = 4000;
        long start = System.nanoTime();

        assertThat(read()).isEqualTo(StoryReader.NOTHING);
        assertThat((System.nanoTime() - start) / 1_000_000).isLessThan(3500);
    }

    private StoryReader.Reading read() {
        return new ModelStoryReader("http://127.0.0.1:" + server.getAddress().getPort() + "/", "test-key", "test-model").read("he loves me");
    }
}
