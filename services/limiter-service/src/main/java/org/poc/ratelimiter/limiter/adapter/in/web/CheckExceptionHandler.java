package org.poc.ratelimiter.limiter.adapter.in.web;

import org.poc.ratelimiter.limiter.adapter.in.web.DecisionMetrics.Result;
import org.poc.ratelimiter.limiter.application.CheckFailedException;
import org.poc.ratelimiter.limiter.domain.InvalidClientAddressException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Maps a check that could not be counted: a bad address is 400, a full store is 500. Neither is 429, and neither
 * lets the request through uncounted; the edge applies the route's setting to a 500.
 */
@RestControllerAdvice(assignableTypes = CheckController.class)
public class CheckExceptionHandler {

    private final DecisionMetrics metrics;

    public CheckExceptionHandler(final DecisionMetrics metrics) {
        this.metrics = metrics;
    }

    @ExceptionHandler(CheckFailedException.class)
    public ResponseEntity<ProblemDetail> onCheckFailed(final CheckFailedException failure) {
        metrics.count(failure.ruleId() == null ? DecisionMetrics.NO_RULE : failure.ruleId(), Result.ERROR);
        if (failure.getCause() instanceof InvalidClientAddressException) {
            return problem(HttpStatus.BAD_REQUEST, "X-Client-IP is not an IP address literal");
        }
        return problem(HttpStatus.INTERNAL_SERVER_ERROR, "the quota store cannot count this request");
    }

    private static ResponseEntity<ProblemDetail> problem(final HttpStatus status, final String detail) {
        return ResponseEntity.status(status).body(ProblemDetail.forStatusAndDetail(status, detail));
    }
}
