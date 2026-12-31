package org.poc.ratelimiter.limiter.adapter.in.web;

import java.time.Duration;
import java.util.Optional;
import org.poc.ratelimiter.limiter.adapter.in.web.DecisionMetrics.Result;
import org.poc.ratelimiter.limiter.application.port.in.CheckQuota;
import org.poc.ratelimiter.limiter.application.port.in.CheckQuota.Verdict;
import org.poc.ratelimiter.limiter.domain.Decision;
import org.poc.ratelimiter.limiter.domain.Rule;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

/**
 * The edge's question: 204 to pass, 403 to refuse. Never 429, because nginx's auth_request counts that as an error.
 * The edge turns 403 into 429. A rule-less path answers 204 with no limit headers.
 */
@RestController
public class CheckController {

    private final CheckQuota checkQuota;
    private final DecisionMetrics metrics;

    public CheckController(final CheckQuota checkQuota, final DecisionMetrics metrics) {
        this.checkQuota = checkQuota;
        this.metrics = metrics;
    }

    @GetMapping("/internal/check")
    public ResponseEntity<Void> check(
            @RequestHeader("X-Original-Path") final String path,
            @RequestHeader("X-Client-IP") final String clientAddress,
            @RequestHeader(name = "X-Api-Key", required = false) final String apiKey) {
        final Optional<Verdict> verdict = checkQuota.check(path, apiKey, clientAddress);
        if (verdict.isEmpty()) {
            metrics.count(DecisionMetrics.NO_RULE, Result.NO_RULE);
            return ResponseEntity.noContent().build();
        }
        final Rule rule = verdict.get().rule();
        final Decision decision = verdict.get().decision();
        final HttpHeaders headers = limitHeaders(rule, decision);
        if (decision.allowed()) {
            metrics.count(rule.id(), Result.ALLOWED);
            return ResponseEntity.noContent().headers(headers).build();
        }
        metrics.count(rule.id(), Result.REFUSED);
        headers.set(HttpHeaders.RETRY_AFTER, String.valueOf(roundUpSeconds(decision.resetAfter())));
        return ResponseEntity.status(HttpStatus.FORBIDDEN).headers(headers).build();
    }

    /** The IETF draft's policy ({@code q} quota, {@code w} window) and state ({@code a} available, {@code w} reset). */
    private static HttpHeaders limitHeaders(final Rule rule, final Decision decision) {
        final HttpHeaders headers = new HttpHeaders();
        headers.set("RateLimit-Policy",
                "\"" + rule.id() + "\";q=" + rule.limit() + ";w=" + rule.window().toSeconds());
        headers.set("RateLimit",
                "\"" + rule.id() + "\";a=" + decision.available() + ";w=" + roundUpSeconds(decision.resetAfter()));
        return headers;
    }

    /** Whole seconds, rounded up, never below 1: 0.2 s gives 1, 1.01 s gives 2. */
    static long roundUpSeconds(final Duration duration) {
        final long seconds = duration.getSeconds() + (duration.getNano() > 0 ? 1 : 0);
        return Math.max(1, seconds);
    }
}
