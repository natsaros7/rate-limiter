package org.poc.ratelimiter.limiter.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.poc.ratelimiter.limiter.application.CheckService;
import org.poc.ratelimiter.limiter.application.ClientResolver;
import org.poc.ratelimiter.limiter.application.port.in.CheckQuota;
import org.poc.ratelimiter.limiter.application.port.in.CheckQuota.Verdict;
import org.poc.ratelimiter.limiter.application.port.out.QuotaStore;
import org.poc.ratelimiter.limiter.application.port.out.QuotaUnavailableException;
import org.poc.ratelimiter.limiter.domain.ClientId;
import org.poc.ratelimiter.limiter.domain.Decision;
import org.poc.ratelimiter.limiter.domain.Plan;
import org.poc.ratelimiter.limiter.domain.Rule;
import org.poc.ratelimiter.limiter.domain.RuleBook;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class CheckControllerTest {

    private static final Rule LOGIN =
            new Rule("login", "/api/login", null, 10, Duration.ofSeconds(60), Rule.Per.IP);
    private static final Rule SEARCH_FREE =
            new Rule("search-free", "/api/search", Plan.FREE, 100, Duration.ofSeconds(60), Rule.Per.KEY_OR_IP);
    private static final Rule SEARCH_PRO =
            new Rule("search-pro", "/api/search", Plan.PRO, 1_000, Duration.ofSeconds(60), Rule.Per.KEY_OR_IP);
    private static final String IP = "203.0.113.7";

    private SimpleMeterRegistry registry;
    private MockMvc mvc;

    private static final class EmptyStore implements QuotaStore {

        @Override
        public Decision tryAcquire(final Rule rule, final ClientId client) {
            return new Decision(true, 0, Duration.ZERO);
        }
    }

    /** A store that is always full: the real exception type from the port. */
    private static final class FullStore implements QuotaStore {

        @Override
        public Decision tryAcquire(final Rule rule, final ClientId client) {
            throw new QuotaUnavailableException("quota store is full");
        }
    }

    private void useCheck(final CheckQuota check) {
        registry = new SimpleMeterRegistry();
        final CheckController controller = new CheckController(check, new DecisionMetrics(registry));
        final CheckExceptionHandler handler = new CheckExceptionHandler(new DecisionMetrics(registry));
        mvc = MockMvcBuilders.standaloneSetup(controller).setControllerAdvice(handler).build();
    }

    private static CheckQuota answering(final Decision decision) {
        return (path, key, ip) -> Optional.of(new Verdict(LOGIN, decision));
    }

    private static CheckQuota realService(final QuotaStore store) {
        return new CheckService(new RuleBook(List.of(SEARCH_FREE, SEARCH_PRO, LOGIN)),
                new ClientResolver(10_000, 1_000), store);
    }

    private MvcResult checkLogin(final String ip) throws Exception {
        return checkPath("/api/login", ip, null);
    }

    private MvcResult checkPath(final String path, final String ip, final String apiKey) throws Exception {
        final var request = get("/internal/check").header("X-Original-Path", path);
        if (ip != null) {
            request.header("X-Client-IP", ip);
        }
        if (apiKey != null) {
            request.header("X-Api-Key", apiKey);
        }
        return mvc.perform(request).andReturn();
    }

    @BeforeEach
    void setUp() {
        useCheck(answering(new Decision(true, 9, Duration.ofSeconds(42))));
    }

    @Test
    void should_answer204WithLimitHeaders_when_allowed() throws Exception {
        mvc.perform(get("/internal/check").header("X-Original-Path", "/api/login").header("X-Client-IP", IP))
                .andExpect(status().isNoContent())
                .andExpect(header().string("RateLimit-Policy", "\"login\";q=10;w=60"))
                .andExpect(header().string("RateLimit", "\"login\";a=9;w=42"))
                .andExpect(header().doesNotExist("Retry-After"));
    }

    @Test
    void should_answer403WithLimitHeaders_when_limitReached() throws Exception {
        useCheck(answering(new Decision(false, 0, Duration.ofSeconds(12))));

        mvc.perform(get("/internal/check").header("X-Original-Path", "/api/login").header("X-Client-IP", IP))
                .andExpect(status().isForbidden())
                .andExpect(header().string("RateLimit-Policy", "\"login\";q=10;w=60"))
                .andExpect(header().string("RateLimit", "\"login\";a=0;w=12"))
                .andExpect(header().string("Retry-After", "12"));
    }

    @ParameterizedTest
    @CsvSource({"200, 1", "1010, 2", "0, 1", "12000, 12"})
    void should_roundRetryAfterUp_when_refused(final long resetMillis, final String expected) throws Exception {
        useCheck(answering(new Decision(false, 0, Duration.ofMillis(resetMillis))));

        mvc.perform(get("/internal/check").header("X-Original-Path", "/api/login").header("X-Client-IP", IP))
                .andExpect(status().isForbidden())
                .andExpect(header().string("Retry-After", expected));
    }

    @Test
    void should_allowWithoutHeaders_when_noRuleMatches() throws Exception {
        useCheck((path, key, ip) -> Optional.empty());

        mvc.perform(get("/internal/check").header("X-Original-Path", "/api/other").header("X-Client-IP", IP))
                .andExpect(status().isNoContent())
                .andExpect(header().doesNotExist("RateLimit-Policy"))
                .andExpect(header().doesNotExist("RateLimit"))
                .andExpect(header().doesNotExist("Retry-After"));
        assertThat(registry.get("limiter.decisions").tag("rule", "none").tag("result", "no_rule").counter().count())
                .isEqualTo(1.0);
    }

    @Test
    void should_answer500_when_storeFull() throws Exception {
        useCheck(realService(new FullStore()));

        mvc.perform(get("/internal/check").header("X-Original-Path", "/api/login").header("X-Client-IP", IP))
                .andExpect(status().isInternalServerError())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(500));
        assertThat(registry.get("limiter.decisions").tag("rule", "login").tag("result", "error").counter().count())
                .isEqualTo(1.0);
    }

    @Test
    void should_answer400_when_clientAddressInvalid() throws Exception {
        useCheck(realService(new EmptyStore()));

        assertThat(checkLogin("example.com").getResponse().getStatus()).isEqualTo(400);
        assertThat(checkPath("/api/other", "", null).getResponse().getStatus()).isEqualTo(400);
        assertThat(registry.get("limiter.decisions").tag("rule", "none").tag("result", "error").counter().count())
                .isEqualTo(2.0);
    }

    @Test
    void should_answer400_when_clientAddressMissing() throws Exception {
        mvc.perform(get("/internal/check").header("X-Original-Path", "/api/login"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void should_pickRuleByKeyPlan_when_searchChecked() throws Exception {
        useCheck(realService(new EmptyStore()));

        assertThat(checkPath("/api/search", IP, "demo-00001").getResponse().getHeader("RateLimit-Policy"))
                .isEqualTo("\"search-pro\";q=1000;w=60");
        assertThat(checkPath("/api/search", IP, "stranger").getResponse().getHeader("RateLimit-Policy"))
                .isEqualTo("\"search-free\";q=100;w=60");
    }

    @Test
    void should_neverAnswer429_when_anyOutcome() throws Exception {
        final List<CheckQuota> outcomes = List.of(
                answering(new Decision(true, 1, Duration.ofSeconds(1))),
                answering(new Decision(false, 0, Duration.ofSeconds(1))),
                (path, key, ip) -> Optional.empty(),
                realService(new FullStore()),
                realService(new EmptyStore()));
        for (final CheckQuota outcome : outcomes) {
            useCheck(outcome);
            assertThat(checkLogin(IP).getResponse().getStatus()).isNotEqualTo(429);
            assertThat(checkLogin("example.com").getResponse().getStatus()).isNotEqualTo(429);
            assertThat(checkLogin(null).getResponse().getStatus()).isNotEqualTo(429);
        }
    }
}
