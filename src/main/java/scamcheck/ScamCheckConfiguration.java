package scamcheck;

import java.time.Clock;
import java.time.ZoneId;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;

@Configuration
@EnableWebSocket
@EnableConfigurationProperties(Settings.class)
class ScamCheckConfiguration {

    @Bean
    Limits limits(Settings settings) {
        return new Limits(Clock.system(ZoneId.of("Europe/London")), settings.callsADay(), settings.familyContactsADay());
    }

    @Bean
    TextSender textSender(Settings settings, Limits limits) {
        return new TwilioTexts(settings, limits);
    }

    @Bean
    StoryReader storyReader(Settings settings) {
        return settings.modelKey().isBlank() ? StoryReader.NONE
            : new ModelStoryReader(settings.modelUrl(), settings.modelKey(), settings.model());
    }

    @Bean
    FamilyCalls familyCalls() {
        return new FamilyCalls();
    }

    @Bean
    TwilioRequestCheck twilioRequestCheck(Settings settings) {
        return new TwilioRequestCheck(settings);
    }

    @Bean
    RelayHandler relayHandler(Settings settings, TextSender texts, StoryReader reader, Limits limits, FamilyCalls families) {
        return new RelayHandler(settings, texts, reader, limits, families);
    }

    @Bean
    WebMvcConfigurer checkVoiceRequests(TwilioRequestCheck check) {
        return new WebMvcConfigurer() {
            @Override
            public void addInterceptors(InterceptorRegistry registry) {
                registry.addInterceptor(check).addPathPatterns("/voice", "/voice/**");
            }
        };
    }

    @Bean
    WebSocketConfigurer relay(RelayHandler handler, TwilioRequestCheck check) {
        // Twilio is not a browser, so there is no web page address to check. The signature is checked instead.
        return registry -> registry.addHandler(handler, "/relay").addInterceptors(check).setAllowedOrigins("*");
    }
}
