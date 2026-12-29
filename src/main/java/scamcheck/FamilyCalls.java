package scamcheck;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Family members waiting to be rung, by Twilio call id. */
class FamilyCalls {

    private final Map<String, Reply.Family> waiting = new ConcurrentHashMap<>();
    private final Map<String, Boolean> joined = new ConcurrentHashMap<>();

    void add(String callId, Reply.Family family) {
        waiting.put(callId, family);
    }

    Reply.Family get(String callId) {
        return waiting.get(callId);
    }

    void join(String callId) {
        joined.put(callId, true);
    }

    boolean hasJoined(String callId) {
        return joined.containsKey(callId);
    }

    void forget(String callId) {
        waiting.remove(callId);
        joined.remove(callId);
    }
}
