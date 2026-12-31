package org.poc.ratelimiter.limiter.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.poc.ratelimiter.limiter.application.port.out.QuotaStore;
import org.poc.ratelimiter.limiter.application.port.out.QuotaUnavailableException;
import org.poc.ratelimiter.limiter.domain.ClientId;
import org.poc.ratelimiter.limiter.domain.Decision;
import org.poc.ratelimiter.limiter.domain.InvalidClientAddressException;
import org.poc.ratelimiter.limiter.domain.Plan;
import org.poc.ratelimiter.limiter.domain.Rule;
import org.poc.ratelimiter.limiter.domain.RuleBook;

class CheckServiceTest {

    private static final String IP = "203.0.113.7";
    private static final Rule SEARCH_FREE =
            new Rule("search-free", "/api/search", Plan.FREE, 100, Duration.ofSeconds(60), Rule.Per.KEY_OR_IP);
    private static final Rule SEARCH_PRO =
            new Rule("search-pro", "/api/search", Plan.PRO, 1_000, Duration.ofSeconds(60), Rule.Per.KEY_OR_IP);
    private static final Rule LOGIN =
            new Rule("login", "/api/login", null, 10, Duration.ofSeconds(60), Rule.Per.IP);
    private static final Decision ALLOWED = new Decision(true, 5, Duration.ofSeconds(30));

    /** Remembers every call and answers with a fixed decision or a fixed failure. */
    private static final class RecordingStore implements QuotaStore {

        private final List<ClientId> calls = new ArrayList<>();
        private final List<String> rules = new ArrayList<>();
        private final RuntimeException failure;

        RecordingStore(final RuntimeException failure) {
            this.failure = failure;
        }

        @Override
        public Decision tryAcquire(final Rule rule, final ClientId client) {
            rules.add(rule.id());
            calls.add(client);
            if (failure != null) {
                throw failure;
            }
            return ALLOWED;
        }
    }

    private static CheckService service(final RecordingStore store) {
        return new CheckService(new RuleBook(List.of(SEARCH_FREE, SEARCH_PRO, LOGIN)),
                new ClientResolver(10_000, 1_000), store);
    }

    @Test
    void should_useSearchPro_when_keyIsPro() {
        final RecordingStore store = new RecordingStore(null);

        final var verdict = service(store).check("/api/search", "demo-00001", IP);

        assertThat(verdict).isPresent();
        assertThat(verdict.get().rule()).isEqualTo(SEARCH_PRO);
        assertThat(verdict.get().decision()).isEqualTo(ALLOWED);
        assertThat(store.calls).containsExactly(ClientId.ofKey("demo-00001"));
    }

    @Test
    void should_useSearchFreeAndIp_when_keyUnknown() {
        final RecordingStore store = new RecordingStore(null);

        final var verdict = service(store).check("/api/search", "not-a-key", IP);

        assertThat(verdict.orElseThrow().rule()).isEqualTo(SEARCH_FREE);
        assertThat(store.calls).containsExactly(ClientId.ofIp(IP));
    }

    @Test
    void should_useLoginRuleAndIp_when_loginPath() {
        final RecordingStore store = new RecordingStore(null);

        final var verdict = service(store).check("/api/login", "demo-00001", IP);

        assertThat(verdict.orElseThrow().rule()).isEqualTo(LOGIN);
        assertThat(store.calls).containsExactly(ClientId.ofIp(IP));
    }

    @Test
    void should_returnEmptyAndNotCount_when_noRuleMatches() {
        final RecordingStore store = new RecordingStore(null);

        assertThat(service(store).check("/api/other", null, IP)).isEmpty();
        assertThat(store.calls).isEmpty();
    }

    @Test
    void should_carryRuleId_when_storeUnavailable() {
        final RecordingStore store = new RecordingStore(new QuotaUnavailableException("quota store is full"));

        assertThatThrownBy(() -> service(store).check("/api/login", null, IP))
                .isInstanceOfSatisfying(CheckFailedException.class, failure -> {
                    assertThat(failure.ruleId()).isEqualTo("login");
                    assertThat(failure.getCause()).isInstanceOf(QuotaUnavailableException.class);
                });
    }

    @Test
    void should_failWithoutRule_when_addressInvalid() {
        final RecordingStore store = new RecordingStore(null);

        assertThatThrownBy(() -> service(store).check("/api/login", null, "example.com"))
                .isInstanceOfSatisfying(CheckFailedException.class, failure -> {
                    assertThat(failure.ruleId()).isNull();
                    assertThat(failure.getCause()).isInstanceOf(InvalidClientAddressException.class);
                });
        assertThatThrownBy(() -> service(store).check("/api/other", null, ""))
                .isInstanceOf(CheckFailedException.class);
        assertThat(store.calls).isEmpty();
    }
}
