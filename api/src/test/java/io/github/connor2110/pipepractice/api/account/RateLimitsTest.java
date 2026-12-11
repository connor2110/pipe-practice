package io.github.connor2110.pipepractice.api.account;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

/** The limits themselves (builder note 51, A), on a clock the test moves. */
class RateLimitsTest {

    private final AtomicLong now = new AtomicLong(Instant.parse("2026-12-11T19:00:05Z").toEpochMilli());

    private final RateLimits limits = new RateLimits(120, 60, new Clock() {
        @Override
        public java.time.ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return Instant.ofEpochMilli(now.get());
        }
    });

    @Test
    void aPiperHas120RequestsAMinuteAndTheNextMinuteStartsAfresh() {
        for (int i = 0; i < 120; i++) {
            assertThat(limits.allowAccount(7)).as("request %d", i + 1).isTrue();
        }
        assertThat(limits.allowAccount(7)).isFalse();
        // Another piper isn't slowed by the first.
        assertThat(limits.allowAccount(8)).isTrue();

        now.addAndGet(60_000);
        assertThat(limits.allowAccount(7)).isTrue();
    }

    @Test
    void anAddressHas60AMinuteApartFromAnyAccount() {
        for (int i = 0; i < 60; i++) {
            assertThat(limits.allowAddress("203.0.113.5")).isTrue();
        }
        assertThat(limits.allowAddress("203.0.113.5")).isFalse();
        assertThat(limits.allowAddress("203.0.113.6")).isTrue();
        assertThat(limits.allowAccount(7)).isTrue();
    }

    @Test
    void onlyOneAssistantMessageAtATimeForEachPiper() {
        assertThat(limits.startAsking(7)).isTrue();
        assertThat(limits.startAsking(7)).isFalse();
        assertThat(limits.startAsking(8)).isTrue();
        limits.doneAsking(7);
        assertThat(limits.startAsking(7)).isTrue();
    }

    @Test
    void theAddressIsCaddysFirstForwardedOneElseTheConnections() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("172.18.0.4");
        assertThat(RateLimits.addressOf(request)).isEqualTo("172.18.0.4");
        request.addHeader("X-Forwarded-For", "203.0.113.5, 172.18.0.3");
        assertThat(RateLimits.addressOf(request)).isEqualTo("203.0.113.5");
    }
}
