package scamcheck;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/** Lets you try the conversation by typing. No phone call is made and no text is sent. */
@RestController
class PracticeController {

    record Started(String id, String text) {
    }

    record Said(String text) {
    }

    /** textNotSent and notRung are what a real call would have done, or null. */
    record Answer(String text, boolean end, String textNotSent, String notRung) {
    }

    private record Practice(Agent agent, PracticeTexts texts) {
    }

    private final Map<String, Practice> calls = new ConcurrentHashMap<>();
    private final StoryReader reader;
    private final Settings settings;

    PracticeController(StoryReader reader, Settings settings) {
        this.reader = reader;
        this.settings = settings;
    }

    @PostMapping("/practice")
    Started start() {
        if (settings.live()) {
            // On a public address, anyone could use up the AI credit here.
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Practice calls are switched off on the live line");
        }
        PracticeTexts texts = new PracticeTexts();
        String id = UUID.randomUUID().toString();
        calls.put(id, new Practice(new Agent(texts, reader, true), texts));
        return new Started(id, Agent.GREETING);
    }

    @PostMapping("/practice/{id}")
    Answer say(@PathVariable String id, @RequestBody Said said) {
        Practice call = calls.get(id);
        if (call == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "That call has ended");
        }
        synchronized (call) {
            Reply reply = call.agent().hear(said.text() == null ? "" : said.text());
            if (reply.end()) {
                calls.remove(id);
            }
            return new Answer(reply.text(), reply.end(), call.texts().messages.isEmpty() ? null : call.texts().messages.getLast(),
                reply.ring() == null ? null : reply.ring().mobile());
        }
    }

    private static class PracticeTexts implements TextSender {
        private final List<String> messages = new ArrayList<>();

        @Override
        public boolean available() {
            return true;
        }

        @Override
        public boolean send(String mobile, String message) {
            messages.add("To " + mobile + ": " + message);
            return true;
        }
    }
}
