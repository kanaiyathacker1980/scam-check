package scamcheck;

import java.util.HashMap;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.server.HandshakeInterceptor;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/** Turns away web requests and live conversations that did not come from Twilio. */
class TwilioRequestCheck implements HandlerInterceptor, HandshakeInterceptor {

    private static final Logger log = LoggerFactory.getLogger(TwilioRequestCheck.class);
    private static final String HEADER = "X-Twilio-Signature";

    private final Settings settings;
    private final TwilioSignature signature;

    TwilioRequestCheck(Settings settings) {
        this.settings = settings;
        this.signature = new TwilioSignature(settings.twilioToken());
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        Map<String, String> fields = new HashMap<>();
        request.getParameterMap().forEach((name, values) -> fields.put(name, values[0]));
        boolean ok = request.getQueryString() == null
            && allowed(settings.publicUrl() + request.getRequestURI(), fields, request.getHeader(HEADER));
        if (!ok) {
            response.setStatus(HttpStatus.FORBIDDEN.value());
        }
        return ok;
    }

    @Override
    public boolean beforeHandshake(ServerHttpRequest request, ServerHttpResponse response, WebSocketHandler handler,
            Map<String, Object> attributes) {
        String url = settings.publicUrl().replaceFirst("^http", "ws") + request.getURI().getRawPath();
        boolean ok = request.getURI().getRawQuery() == null && allowed(url, Map.of(), request.getHeaders().getFirst(HEADER));
        if (!ok) {
            response.setStatusCode(HttpStatus.FORBIDDEN);
        }
        return ok;
    }

    @Override
    public void afterHandshake(ServerHttpRequest request, ServerHttpResponse response, WebSocketHandler handler, Exception e) {
    }

    private boolean allowed(String url, Map<String, String> fields, String header) {
        boolean ok = settings.live() && signature.matches(url, fields, header);
        if (!ok) {
            log.warn("Turned away a request that was not signed by Twilio");
        }
        return ok;
    }
}
