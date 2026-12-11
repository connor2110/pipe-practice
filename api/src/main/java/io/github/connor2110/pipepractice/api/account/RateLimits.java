package io.github.connor2110.pipepractice.api.account;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Clock;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Rate limits (builder note 51, A; Connor, 11 Dec 2026: "go with your suggestion"): each signed-in
 * piper may make {@code perAccount} requests a minute (120); without sign-in, each address may make
 * {@code perAddress} (60) to what's open without it (the account check, the sign-in start). Over
 * the limit is a 429 with {@link #TOO_MANY}. /health is never limited: the deploy and Docker's own
 * check use it. Only with sign-in required, as on the server: with sign-in off (a developer's
 * machine, CI) everyone is account 1.
 *
 * <p>Kept in memory: right while there's one API container. With two or more, each would count
 * apart, and the limits would want a shared store (the database, say).
 */
@Component
public class RateLimits {

    /** What the piper is told. */
    public static final String TOO_MANY = "Too many requests, try again in a minute.";

    /** Asked while the assistant is still answering the same piper's last message. */
    public static final String ASSISTANT_BUSY = "The assistant is still answering your last message. Wait for it, then send this again.";

    /** Beyond this many keys, those from earlier minutes are cleared out as the next is counted. */
    private static final int PRUNE_AT = 10_000;

    private final int perAccount;
    private final int perAddress;
    private final Clock clock;
    private final ConcurrentHashMap<String, Window> windows = new ConcurrentHashMap<>();
    private final Set<Long> asking = ConcurrentHashMap.newKeySet();

    /** A key's count in one minute (minutes since 1970). */
    private record Window(long minute, int count) {
    }

    @Autowired
    RateLimits(@Value("${birl.rate-limit.per-account:120}") int perAccount,
            @Value("${birl.rate-limit.per-address:60}") int perAddress) {
        this(perAccount, perAddress, Clock.systemUTC());
    }

    RateLimits(int perAccount, int perAddress, Clock clock) {
        this.perAccount = perAccount;
        this.perAddress = perAddress;
        this.clock = clock;
    }

    /** Counts one request of this signed-in piper's; false once they're over the minute's limit. */
    public boolean allowAccount(long account) {
        return allow("account:" + account, perAccount);
    }

    /** Counts one request from this address without sign-in; false once it's over the minute's limit. */
    public boolean allowAddress(String address) {
        return allow("address:" + address, perAddress);
    }

    private boolean allow(String key, int limit) {
        long minute = clock.millis() / 60_000;
        if (windows.size() > PRUNE_AT) {
            windows.values().removeIf(window -> window.minute() < minute);
        }
        Window now = windows.compute(key, (k, old) -> old == null || old.minute() != minute
                ? new Window(minute, 1) : new Window(minute, old.count() + 1));
        return now.count() <= limit;
    }

    /**
     * Marks the piper's assistant message as under way: false if one already is, and then the new
     * one is refused before it takes from the monthly allowance. Pair with {@link #doneAsking}.
     */
    public boolean startAsking(long account) {
        return asking.add(account);
    }

    public void doneAsking(long account) {
        asking.remove(account);
    }

    /**
     * The piper's address: as Caddy gives it, the first of X-Forwarded-For (nginx passes it on
     * unchanged); without one (a request made inside the stack), the connection's own.
     */
    static String addressOf(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].strip();
        }
        return request.getRemoteAddr();
    }

    /** The 429, as Problem Details like every other refusal, with a minute to wait. */
    static void refuse(HttpServletResponse response) throws IOException {
        response.setStatus(429);
        response.setHeader("Retry-After", "60");
        response.setContentType("application/problem+json");
        response.getWriter().write("{\"type\":\"about:blank\",\"title\":\"Too Many Requests\",\"status\":429,\"detail\":\""
                + TOO_MANY + "\"}");
    }
}
