package org.poc.ratelimiter.limiter.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.poc.ratelimiter.limiter.domain.ClientId;
import org.poc.ratelimiter.limiter.domain.InvalidClientAddressException;
import org.poc.ratelimiter.limiter.domain.Plan;
import org.poc.ratelimiter.limiter.domain.Rule;

class ClientResolverTest {

    /** The shipped split: 10,000 known demo keys, the first 1,000 of them pro. */
    private static final ClientResolver RESOLVER = new ClientResolver(10_000, 1_000);
    private static final String IP = "203.0.113.7";
    private static final Rule SEARCH_FREE =
            new Rule("search-free", "/api/search", Plan.FREE, 100, Duration.ofSeconds(60), Rule.Per.KEY_OR_IP);
    private static final Rule LOGIN =
            new Rule("login", "/api/login", null, 10, Duration.ofSeconds(60), Rule.Per.IP);

    @Test
    void should_useKey_when_keyKnown() {
        assertThat(RESOLVER.clientFor(SEARCH_FREE, "demo-00001", IP)).isEqualTo(ClientId.ofKey("demo-00001"));
        assertThat(RESOLVER.planFor("demo-00001")).isEqualTo(Plan.PRO);
        assertThat(RESOLVER.planFor("demo-01001")).isEqualTo(Plan.FREE);
        assertThat(RESOLVER.clientFor(SEARCH_FREE, "demo-01001", IP)).isEqualTo(ClientId.ofKey("demo-01001"));
        assertThat(RESOLVER.planFor("demo-10000")).isEqualTo(Plan.FREE);
        assertThat(RESOLVER.clientFor(SEARCH_FREE, "demo-10000", IP)).isEqualTo(ClientId.ofKey("demo-10000"));
    }

    @Test
    void should_giveBoundaryPlans_when_keysAtSplit() {
        assertThat(RESOLVER.planFor("demo-01000")).isEqualTo(Plan.PRO);
        assertThat(RESOLVER.planFor("demo-01001")).isEqualTo(Plan.FREE);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "   ", "demo-00000", "demo-0001", "demo-000001", "demo-1234x", "demo-10001",
            "DEMO-00001", "demo-00001 ", "abc", "pro-00001"})
    void should_useIp_when_keyUnknown(final String apiKey) {
        assertThat(RESOLVER.planFor(apiKey)).isEqualTo(Plan.FREE);
        assertThat(RESOLVER.clientFor(SEARCH_FREE, apiKey, IP)).isEqualTo(ClientId.ofIp(IP));
    }

    @ParameterizedTest
    @MethodSource("longAndNonAsciiKeys")
    void should_useIp_when_keyIsLongOrNonAscii(final String apiKey) {
        assertThat(RESOLVER.planFor(apiKey)).isEqualTo(Plan.FREE);
        assertThat(RESOLVER.clientFor(SEARCH_FREE, apiKey, IP)).isEqualTo(ClientId.ofIp(IP));
    }

    static Stream<Arguments> longAndNonAsciiKeys() {
        return Stream.of(
                Arguments.of("demo-" + "9".repeat(100_000)),
                Arguments.of("x".repeat(100_000)),
                Arguments.of("demo-0000١"),
                Arguments.of("démo-00001"));
    }

    @Test
    void should_ignoreKey_when_ruleIsPerIp() {
        assertThat(RESOLVER.planFor("demo-00001")).isEqualTo(Plan.PRO);
        assertThat(RESOLVER.clientFor(LOGIN, "demo-00001", IP)).isEqualTo(ClientId.ofIp(IP));
    }

    @Test
    void should_groupIpv6By64_when_resolving() {
        assertThat(RESOLVER.clientFor(LOGIN, null, "2001:db8:1:2::1"))
                .isEqualTo(RESOLVER.clientFor(LOGIN, null, "2001:db8:1:2:ffff::9"));
    }

    @Test
    void should_rejectHostName_when_addressIsNotLiteral() {
        assertThatThrownBy(() -> RESOLVER.clientFor(LOGIN, null, "example.com"))
                .isInstanceOf(InvalidClientAddressException.class);
    }
}
