package scamcheck;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

import org.junit.jupiter.api.Test;

class LimitsTest {

    @Test
    void stopsAtTheLimitAndStartsAgainTheNextDay() {
        MovingClock clock = new MovingClock();
        Limits limits = new Limits(clock, 2, 1);

        assertThat(limits.takeCall()).isTrue();
        assertThat(limits.takeCall()).isTrue();
        assertThat(limits.takeCall()).isFalse();
        assertThat(limits.takeFamilyContact()).isTrue();
        assertThat(limits.takeFamilyContact()).isFalse();
        assertThat(limits.familyContactsLeft()).isFalse();

        clock.now = clock.now.plus(Duration.ofDays(1));

        assertThat(limits.takeCall()).isTrue();
        assertThat(limits.familyContactsLeft()).isTrue();
    }

    private static class MovingClock extends Clock {
        Instant now = Instant.parse("2027-01-10T12:00:00Z");

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }
}
