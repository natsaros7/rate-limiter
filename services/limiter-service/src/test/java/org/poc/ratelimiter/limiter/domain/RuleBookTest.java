package org.poc.ratelimiter.limiter.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class RuleBookTest {

    private static final Rule SEARCH_FREE =
            new Rule("search-free", "/api/search", Plan.FREE, 100, Duration.ofSeconds(60), Rule.Per.KEY_OR_IP);
    private static final Rule SEARCH_PRO =
            new Rule("search-pro", "/api/search", Plan.PRO, 1_000, Duration.ofSeconds(60), Rule.Per.KEY_OR_IP);
    private static final Rule LOGIN =
            new Rule("login", "/api/login", null, 10, Duration.ofSeconds(60), Rule.Per.IP);

    private static RuleBook defaults() {
        return new RuleBook(List.of(SEARCH_FREE, SEARCH_PRO, LOGIN));
    }

    @Test
    void should_resolveSearchRuleByPlan_when_pathIsSearch() {
        final RuleBook book = defaults();

        assertThat(book.find("/api/search", Plan.FREE)).contains(SEARCH_FREE);
        assertThat(book.find("/api/search", Plan.PRO)).contains(SEARCH_PRO);
    }

    @Test
    void should_resolveLoginRule_when_anyPlan() {
        final RuleBook book = defaults();

        assertThat(book.find("/api/login", Plan.FREE)).contains(LOGIN);
        assertThat(book.find("/api/login", Plan.PRO)).contains(LOGIN);
    }

    @Test
    void should_returnEmpty_when_pathHasNoRule() {
        final RuleBook book = defaults();

        assertThat(book.find("/api/other", Plan.FREE)).isEqualTo(Optional.empty());
        assertThat(book.find("/api/search/x", Plan.FREE)).isEqualTo(Optional.empty());
        assertThat(book.find("/API/search", Plan.FREE)).isEqualTo(Optional.empty());
    }

    @Test
    void should_rejectLimit_when_notPositive() {
        assertThatThrownBy(() -> new Rule("bad", "/bad", null, 0, Duration.ofSeconds(60), Rule.Per.IP))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("limit");
    }

    @Test
    void should_rejectWindow_when_notPositive() {
        assertThatThrownBy(() -> new Rule("bad", "/bad", null, 1, Duration.ZERO, Rule.Per.IP))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("window");
        assertThatThrownBy(() -> new Rule("bad", "/bad", null, 1, Duration.ofSeconds(-1), Rule.Per.IP))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("window");
    }

    @Test
    void should_rejectWindow_when_notWholeSeconds() {
        assertThatThrownBy(() -> new Rule("bad", "/bad", null, 1, Duration.ofMillis(1500), Rule.Per.IP))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("window");
    }

    @Test
    void should_rejectDuplicateId_when_idRepeats() {
        final Rule duplicate = new Rule("login", "/api/other", null, 5, Duration.ofSeconds(60), Rule.Per.IP);

        assertThatThrownBy(() -> new RuleBook(List.of(LOGIN, duplicate)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("id")
                .hasMessageContaining("login");
    }

    @Test
    void should_rejectPath_when_planHasNoRule() {
        assertThatThrownBy(() -> new RuleBook(List.of(SEARCH_PRO, LOGIN)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("/api/search")
                .hasMessageContaining("FREE");
    }

    @Test
    void should_acceptDefaults_when_rulesAreTheShippedSet() {
        assertThat(defaults().find("/api/search", Plan.FREE)).isPresent();
        assertThat(LOGIN.limit()).isEqualTo(10);
        assertThat(LOGIN.per()).isEqualTo(Rule.Per.IP);
        assertThat(LOGIN.plan()).isNull();
    }
}
