package org.hashtagcms.support.httpclient;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.net.Inet4Address;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Checks the URL of a module's service call ({@code data_handler}) before the server requests it, and every
 * redirect target, so a module cannot be used to reach cloud metadata or other hosts the server should not call
 * (SSRF). PHP: {@code HashtagCms\Core\Utils\ServiceUrlGuard}.
 *
 * <p>Always refused: a scheme other than http/https, link-local addresses (169.254.0.0/16 and fe80::/10, which hold
 * the cloud metadata endpoints), unspecified and multicast addresses, and the known metadata host names.
 * Configurable under {@code htcms.security.service-urls}:
 * <ul>
 *   <li>{@code allowed-hosts}: when not empty, only these hosts ({@code *.example.com} also allows subdomains);</li>
 *   <li>{@code block-private}: also refuse loopback and private networks. Off by default, because service modules
 *       often call the site's own API or internal services.</li>
 * </ul>
 */
@Component
@ConfigurationProperties("htcms.security.service-urls")
@Data
public class ServiceUrlGuard {

    private static final Set<String> METADATA_HOSTS =
            Set.of("metadata.google.internal", "metadata", "instance-data", "instance-data.ec2.internal");

    private List<String> allowedHosts = new ArrayList<>();
    private boolean blockPrivate = false;

    /** Why the URL is refused, or null when it may be called. */
    public String refusal(String url) {
        URI uri;
        try {
            uri = URI.create(url == null ? "" : url.trim());
        } catch (IllegalArgumentException e) {
            return "Service URL is not a valid URL.";
        }
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        if (!scheme.equals("http") && !scheme.equals("https")) {
            return "Service URL must use http or https.";
        }
        String host = uri.getHost();
        if (host == null || host.isBlank()) {
            return "Service URL is not a valid absolute URL.";
        }
        host = host.toLowerCase(Locale.ROOT);
        if (host.startsWith("[") && host.endsWith("]")) {
            host = host.substring(1, host.length() - 1);
        }
        if (METADATA_HOSTS.contains(host)) {
            return "Service URL host is not allowed.";
        }
        if (allowedHosts != null && allowedHosts.stream().anyMatch(h -> h != null && !h.isBlank())
                && !hostListed(host)) {
            return "Service URL host is not in htcms.security.service-urls.allowed-hosts.";
        }
        InetAddress[] addresses;
        try {
            addresses = InetAddress.getAllByName(host);
        } catch (UnknownHostException e) {
            return null; // the call itself fails with the real error
        }
        for (InetAddress address : addresses) {
            if (alwaysBlocked(address) || (blockPrivate && isPrivate(address))) {
                return "Service URL points to an address the server may not call.";
            }
        }
        return null;
    }

    /** Throws {@link IllegalArgumentException} when the URL is refused. */
    public void check(String url) {
        String reason = refusal(url);
        if (reason != null) {
            throw new IllegalArgumentException(reason);
        }
    }

    private boolean hostListed(String host) {
        for (String entry : allowedHosts) {
            if (entry == null) continue;
            String e = entry.trim().toLowerCase(Locale.ROOT);
            if (e.isEmpty()) continue;
            if (e.equals(host) || (e.startsWith("*.") && host.endsWith(e.substring(1)))) {
                return true;
            }
        }
        return false;
    }

    static boolean alwaysBlocked(InetAddress a) {
        if (a.isLinkLocalAddress() || a.isAnyLocalAddress() || a.isMulticastAddress()) {
            return true;
        }
        byte[] b = a.getAddress();
        if (a instanceof Inet4Address) {
            int first = b[0] & 0xFF;
            return first == 0 || first >= 240
                    || ((first == 100) && (b[1] & 0xFF) == 100 && (b[2] & 0xFF) == 100 && (b[3] & 0xFF) == 200);
        }
        if (a instanceof Inet6Address) {
            // fd00:ec2::254, the AWS metadata endpoint over IPv6
            byte[] aws = {(byte) 0xfd, 0, 0x0e, (byte) 0xc2, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0x02, 0x54};
            return java.util.Arrays.equals(b, aws);
        }
        return false;
    }

    static boolean isPrivate(InetAddress a) {
        if (a.isLoopbackAddress() || a.isSiteLocalAddress()) {
            return true;
        }
        byte[] b = a.getAddress();
        if (a instanceof Inet4Address) {
            return (b[0] & 0xFF) == 100 && ((b[1] & 0xFF) & 0xC0) == 64; // 100.64.0.0/10
        }
        return (b[0] & 0xFE) == 0xFC; // fc00::/7
    }
}
