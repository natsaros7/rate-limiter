package org.poc.ratelimiter.limiter.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class ClientIdTest {

    @Test
    void should_shareCounter_when_ipv6AddressesAreInOneBlock() {
        assertThat(ClientId.ofIp("2001:db8:0:1::1")).isEqualTo(ClientId.ofIp("2001:db8:0:1:ffff:ffff:ffff:ffff"));
    }

    @Test
    void should_splitCounter_when_ipv6AddressesAreInDifferentBlocks() {
        assertThat(ClientId.ofIp("2001:db8:0:1::1")).isNotEqualTo(ClientId.ofIp("2001:db8:0:2::1"));
    }

    @Test
    void should_splitCounter_when_bit64DiffersAndIgnoreBit65() {
        // The last bit of the fourth group is bit 64: it splits the block.
        assertThat(ClientId.ofIp("2001:db8:0:0::1")).isNotEqualTo(ClientId.ofIp("2001:db8:0:1::1"));
        // The first bit of the fifth group is bit 65: it is inside the /64 block and does not split it.
        assertThat(ClientId.ofIp("2001:db8:0:0:8000::1")).isEqualTo(ClientId.ofIp("2001:db8:0:0::1"));
    }

    @Test
    void should_matchOneAddress_when_shortAndLongFormsAreUsed() {
        assertThat(ClientId.ofIp("2001:db8::1"))
                .isEqualTo(ClientId.ofIp("2001:0db8:0000:0000:0000:0000:0000:0001"));
    }

    @Test
    void should_countIpv4AndMappedIpv4AsOneAddress_when_writtenDifferently() {
        assertThat(ClientId.ofIp("1.2.3.4").value()).isEqualTo("ip:1.2.3.4");
        assertThat(ClientId.ofIp("::ffff:1.2.3.4")).isEqualTo(ClientId.ofIp("1.2.3.4"));
    }

    @Test
    void should_neverMergeDifferentIpv4Addresses() {
        assertThat(ClientId.ofIp("1.2.3.4")).isNotEqualTo(ClientId.ofIp("1.2.3.5"));
        assertThat(ClientId.ofIp("::ffff:1.2.3.4")).isNotEqualTo(ClientId.ofIp("::ffff:1.2.3.5"));
    }

    @Test
    void should_rejectHostName_when_nameWouldResolve() {
        assertThatThrownBy(() -> ClientId.ofIp("localhost")).isInstanceOf(InvalidClientAddressException.class);
        assertThatThrownBy(() -> ClientId.ofIp("no-such-host.invalid"))
                .isInstanceOf(InvalidClientAddressException.class);
    }

    @Test
    void should_rejectNonLiteral_when_inputIsNullOrEmptyOrScoped() {
        assertThatThrownBy(() -> ClientId.ofIp(null)).isInstanceOf(InvalidClientAddressException.class);
        assertThatThrownBy(() -> ClientId.ofIp("")).isInstanceOf(InvalidClientAddressException.class);
        assertThatThrownBy(() -> ClientId.ofIp("fe80::1%eth0")).isInstanceOf(InvalidClientAddressException.class);
    }

    @Test
    void should_notEqualIpId_when_keyHasSameText() {
        assertThat(ClientId.ofKey("1.2.3.4")).isNotEqualTo(ClientId.ofIp("1.2.3.4"));
        assertThat(ClientId.ofKey("1.2.3.4").value()).isEqualTo("key:1.2.3.4");
    }

    @Test
    void should_rejectValue_when_prefixIsMissing() {
        assertThatThrownBy(() -> new ClientId("1.2.3.4")).isInstanceOf(IllegalArgumentException.class);
    }
}
