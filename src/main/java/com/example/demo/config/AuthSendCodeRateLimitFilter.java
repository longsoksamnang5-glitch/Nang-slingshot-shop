package com.example.demo.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

public class AuthSendCodeRateLimitFilter extends OncePerRequestFilter {

    private static final int MAX_REQUESTS = 10;
    private static final int MAX_TRACKED_ADDRESSES = 10_000;
    private static final Duration WINDOW = Duration.ofMinutes(1);
    private static final String LIMIT_MESSAGE =
            "Too many verification code requests. Wait before trying again.";

    private final Clock clock;
    private final Map<String, RequestWindow> windows = new HashMap<>();

    public AuthSendCodeRateLimitFilter(Clock clock) {
        this.clock = clock;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !"POST".equalsIgnoreCase(request.getMethod())
                || !"/auth/send-code".equals(request.getServletPath());
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        Decision decision = checkLimit(request.getRemoteAddr());
        if (!decision.allowed()) {
            response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
            response.setHeader("Retry-After", Integer.toString(decision.retryAfterSeconds()));
            response.setContentType("application/json");
            response.setCharacterEncoding("UTF-8");
            response.getWriter().write("""
                    {"message":"%s","retryAfterSeconds":%d}
                    """.formatted(LIMIT_MESSAGE, decision.retryAfterSeconds()));
            return;
        }
        filterChain.doFilter(request, response);
    }

    private synchronized Decision checkLimit(String remoteAddress) {
        Instant now = clock.instant();
        String ipAddress = remoteAddress == null || remoteAddress.isBlank()
                ? "unknown" : remoteAddress;
        RequestWindow current = windows.get(ipAddress);
        if (current == null || !current.startedAt().plus(WINDOW).isAfter(now)) {
            if (current == null && windows.size() >= MAX_TRACKED_ADDRESSES) {
                windows.entrySet().removeIf(entry ->
                        !entry.getValue().startedAt().plus(WINDOW).isAfter(now));
            }
            if (current == null && windows.size() >= MAX_TRACKED_ADDRESSES) {
                return new Decision(false, (int) WINDOW.toSeconds());
            }
            windows.put(ipAddress, new RequestWindow(now, 1));
            return new Decision(true, 0);
        }
        if (current.requests() >= MAX_REQUESTS) {
            long secondsRemaining = Duration.between(now, current.startedAt().plus(WINDOW)).toSeconds();
            return new Decision(false, (int) Math.max(1, secondsRemaining + 1));
        }
        windows.put(ipAddress, new RequestWindow(current.startedAt(), current.requests() + 1));
        return new Decision(true, 0);
    }

    private record RequestWindow(Instant startedAt, int requests) {
    }

    private record Decision(boolean allowed, int retryAfterSeconds) {
    }
}
