package org.poc.ratelimiter.limiter.domain;

import java.net.InetAddress;
import java.util.regex.Pattern;

/**
 * Who a counter belongs to: {@code key:<api key>} or {@code ip:<address>}.
 * An IPv6 address counts per /64 block; IPv4, and IPv4 written as IPv6, counts per address.
 */
public record ClientId(String value) {

    private static final Pattern LITERAL_CHARS = Pattern.compile("[0-9A-Fa-f:.]+");
    private static final String KEY_PREFIX = "key:";
    private static final String IP_PREFIX = "ip:";
    private static final int IPV4_LENGTH = 4;
    private static final int IPV6_LENGTH = 16;
    private static final int IPV4_MAPPED_OFFSET = 12;
    private static final int PREFIX_GROUPS = 4;

    public ClientId {
        if (value == null || !(value.startsWith(KEY_PREFIX) || value.startsWith(IP_PREFIX))) {
            throw new IllegalArgumentException("client id must start with key: or ip:");
        }
    }

    public static ClientId ofKey(final String apiKey) {
        return new ClientId(KEY_PREFIX + apiKey);
    }

    /**
     * Parses an IP address literal. Host names are rejected without a DNS lookup:
     * {@link InetAddress#ofLiteral(String)} never resolves names, and the character check rejects the rest.
     *
     * @throws InvalidClientAddressException when the input is not an IP address literal
     */
    public static ClientId ofIp(final String address) {
        if (address == null || !LITERAL_CHARS.matcher(address).matches()) {
            throw new InvalidClientAddressException("client address is not an IP address literal");
        }
        final byte[] bytes;
        try {
            bytes = InetAddress.ofLiteral(address).getAddress();
        } catch (final IllegalArgumentException e) {
            throw new InvalidClientAddressException("client address is not an IP address literal");
        }
        if (bytes.length == IPV4_LENGTH) {
            return new ClientId(IP_PREFIX + ipv4(bytes, 0));
        }
        if (bytes.length != IPV6_LENGTH) {
            throw new InvalidClientAddressException("client address is not an IP address literal");
        }
        if (isIpv4Mapped(bytes)) {
            return new ClientId(IP_PREFIX + ipv4(bytes, IPV4_MAPPED_OFFSET));
        }
        return new ClientId(IP_PREFIX + ipv6Prefix64(bytes));
    }

    private static boolean isIpv4Mapped(final byte[] bytes) {
        for (int i = 0; i < IPV4_MAPPED_OFFSET - 2; i++) {
            if (bytes[i] != 0) {
                return false;
            }
        }
        return (bytes[10] & 0xff) == 0xff && (bytes[11] & 0xff) == 0xff;
    }

    private static String ipv4(final byte[] bytes, final int offset) {
        return (bytes[offset] & 0xff) + "." + (bytes[offset + 1] & 0xff) + "."
                + (bytes[offset + 2] & 0xff) + "." + (bytes[offset + 3] & 0xff);
    }

    /** The first 64 bits as four hex groups, so two addresses in one block give the same text. */
    private static String ipv6Prefix64(final byte[] bytes) {
        final StringBuilder text = new StringBuilder();
        for (int group = 0; group < PREFIX_GROUPS; group++) {
            final int high = bytes[2 * group] & 0xff;
            final int low = bytes[2 * group + 1] & 0xff;
            text.append(Integer.toHexString(high << 8 | low)).append(':');
        }
        return text.append(":/64").toString();
    }
}
