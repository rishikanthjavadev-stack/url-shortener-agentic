package com.rishi.shortener.link;

import java.net.InetAddress;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.UnknownHostException;
import java.util.Locale;
import org.springframework.stereotype.Component;

/**
 * Decides which targets may be shortened. Host names are not resolved through DNS,
 * so a public name that points to a private address is not caught here.
 */
@Component
public class UrlPolicy {

    private static final String OCTET = "(25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)";
    private static final String DOTTED_DECIMAL = OCTET + "(\\." + OCTET + "){3}";

    public boolean isAllowed(String url) {
        URI uri;
        try {
            uri = new URI(url);
        } catch (URISyntaxException e) {
            return false;
        }
        String scheme = uri.getScheme();
        String host = uri.getHost();
        if (scheme == null || host == null || uri.getUserInfo() != null) {
            return false;
        }
        if (!scheme.equalsIgnoreCase("http") && !scheme.equalsIgnoreCase("https")) {
            return false;
        }
        String name = host.toLowerCase(Locale.ROOT);
        if (name.endsWith(".")) {
            name = name.substring(0, name.length() - 1);
        }
        if (name.equals("localhost") || name.endsWith(".localhost")
                || name.endsWith(".local") || name.endsWith(".internal")) {
            return false;
        }
        if (name.startsWith("[")) {
            return isPublicAddress(name);
        }
        // A single word such as "intranet" resolves inside private networks.
        if (!name.contains(".")) {
            return false;
        }
        // Browsers read a numeric last label as an IPv4 address, including forms such as
        // 2130706433 or 0177.0.0.1, so only plain dotted decimal is accepted.
        String lastLabel = name.substring(name.lastIndexOf('.') + 1);
        if (lastLabel.matches("\\d+|0x[0-9a-f]*")) {
            return name.matches(DOTTED_DECIMAL) && isPublicAddress(name);
        }
        return true;
    }

    private boolean isPublicAddress(String literal) {
        try {
            InetAddress address = InetAddress.getByName(literal);
            byte[] bytes = address.getAddress();
            boolean uniqueLocalV6 = bytes.length == 16 && (bytes[0] & 0xfe) == 0xfc;
            return !(address.isAnyLocalAddress() || address.isLoopbackAddress()
                    || address.isLinkLocalAddress() || address.isSiteLocalAddress()
                    || address.isMulticastAddress() || uniqueLocalV6);
        } catch (UnknownHostException e) {
            return false;
        }
    }
}
