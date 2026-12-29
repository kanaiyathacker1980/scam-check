package scamcheck;

import java.io.IOException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Holds live conversations over Twilio Conversation Relay: Twilio sends the caller's words and speaks our replies. */
class RelayHandler extends TextWebSocketHandler implements DisposableBean {

    private static final Logger log = LoggerFactory.getLogger(RelayHandler.class);
    private static final String STILL_THERE = "Are you still there? Take your time.";
    private static final String GIVING_UP = "I can't hear you, so I'll say goodbye. If you are worried, hang up and ring 159 to reach your bank.";
    private static final String TOO_LONG = "I'm sorry, I have to end this call now. If you are worried, ring 159 to reach your bank.";

    private final JsonMapper json = new JsonMapper();
    private final ScheduledExecutorService timers = Executors.newScheduledThreadPool(2);
    private final Map<String, Call> calls = new ConcurrentHashMap<>();
    private final Settings settings;
    private final TextSender texts;
    private final StoryReader reader;
    private final Limits limits;
    private final FamilyCalls families;

    RelayHandler(Settings settings, TextSender texts, StoryReader reader, Limits limits, FamilyCalls families) {
        this.settings = settings;
        this.texts = texts;
        this.reader = reader;
        this.limits = limits;
        this.families = families;
    }

    @Override
    protected void handleTextMessage(WebSocketSession socket, TextMessage message) throws IOException {
        JsonNode event = json.readTree(message.getPayload());
        String type = event.path("type").asString("");
        if (type.equals("setup")) {
            Call call = new Call(socket, event.path("callSid").asString(""));
            calls.put(socket.getId(), call);
            call.start();
            return;
        }
        Call call = calls.get(socket.getId());
        if (call == null) {
            log.warn("A {} message came before setup", type);
            return;
        }
        switch (type) {
            case "prompt" -> {
                if (event.path("last").asBoolean(true)) {
                    call.hear(event.path("voicePrompt").asString(""));
                }
            }
            case "error" -> log.warn("Conversation Relay reported: {}", event.path("description").asString(""));
            default -> { }
        }
    }

    @Override
    public void afterConnectionClosed(WebSocketSession socket, CloseStatus status) {
        Call call = calls.remove(socket.getId());
        if (call != null) {
            call.stop();
        }
    }

    @Override
    public void destroy() {
        timers.shutdownNow();
    }

    private class Call {
        private final WebSocketSession socket;
        private final String id;
        private final Agent agent;
        private Future<?> silence;
        private Future<?> tooLong;
        private boolean asked;
        private boolean over;

        Call(WebSocketSession socket, String id) {
            this.socket = socket;
            this.id = id;
            this.agent = new Agent(texts, reader, limits.familyContactsLeft());
        }

        synchronized void start() {
            tooLong = timers.schedule(() -> finish(TOO_LONG), settings.longestCallMinutes(), TimeUnit.MINUTES);
            waitForCaller(Agent.GREETING);
        }

        synchronized void hear(String said) {
            if (over) {
                return;
            }
            silence.cancel(false);
            asked = false;
            Reply reply = agent.hear(said);
            if (reply.ring() != null) {
                families.add(id, reply.ring());
                // Phone numbers are not kept if the caller hangs up before the family call.
                timers.schedule(() -> families.forget(id), 20, TimeUnit.MINUTES);
            }
            if (reply.end()) {
                finish(reply.text());
            } else {
                speak(reply.text());
                waitForCaller(reply.text());
            }
        }

        private void waitForCaller(String spoken) {
            silence = timers.schedule(this::nobodySpoke, secondsToSay(spoken) + settings.silenceSeconds(), TimeUnit.SECONDS);
        }

        private synchronized void nobodySpoke() {
            if (over) {
                return;
            }
            if (asked) {
                finish(GIVING_UP);
                return;
            }
            asked = true;
            speak(STILL_THERE);
            waitForCaller(STILL_THERE);
        }

        /** Says the last words, then gives the call back to Twilio once they have been heard. */
        private synchronized void finish(String lastWords) {
            if (over) {
                return;
            }
            speak(lastWords);
            stop();
            timers.schedule(() -> send(Map.of("type", "end")), secondsToSay(lastWords) + 1, TimeUnit.SECONDS);
        }

        synchronized void stop() {
            over = true;
            silence.cancel(false);
            tooLong.cancel(false);
        }

        private void speak(String text) {
            send(Map.of("type", "text", "token", text, "last", true));
        }

        private synchronized void send(Map<String, Object> message) {
            if (!socket.isOpen()) {
                return;
            }
            try {
                socket.sendMessage(new TextMessage(json.writeValueAsString(message)));
            } catch (IOException e) {
                log.warn("Could not reach the caller ({})", e.getClass().getSimpleName());
            }
        }

        private long secondsToSay(String text) {
            return text.length() / settings.lettersASecond();
        }
    }
}
