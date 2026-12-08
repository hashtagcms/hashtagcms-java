package org.hashtagcms.api.gateway;

import java.util.Locale;

/**
 * How a request's host is compared with a site's domain and with the domain map: the scheme, any path, the port and a
 * leading {@code www.} don't count, and case doesn't either. So {@code https://www.example.com:8443/} and
 * {@code example.com} are the same site.
 */
public final class SiteHosts {

    private SiteHosts() {
    }

    /** {@code value} reduced to its bare host ({@code example.com}), or {@code ""} when it has none. */
    public static String normalize(String value) {
        if (value == null) {
            return "";
        }
        String s = value.trim().toLowerCase(Locale.ROOT);
        int scheme = s.indexOf("://");
        if (scheme >= 0) {
            s = s.substring(scheme + 3);
        }
        int cut = indexOfAny(s, "/?#");
        if (cut >= 0) {
            s = s.substring(0, cut);
        }
        int at = s.lastIndexOf('@');
        if (at >= 0) {
            s = s.substring(at + 1);
        }
        if (s.startsWith("[")) { // IPv6 literal: [::1]:8080
            int end = s.indexOf(']');
            s = end > 0 ? s.substring(0, end + 1) : s;
        } else {
            int colon = s.indexOf(':');
            if (colon >= 0) {
                s = s.substring(0, colon);
            }
        }
        while (s.endsWith(".")) {
            s = s.substring(0, s.length() - 1);
        }
        if (s.startsWith("www.")) {
            s = s.substring(4);
        }
        return s;
    }

    /** Whether two hosts or domains name the same site under {@link #normalize}. */
    public static boolean same(String a, String b) {
        String na = normalize(a);
        return !na.isEmpty() && na.equals(normalize(b));
    }

    private static int indexOfAny(String s, String chars) {
        for (int i = 0; i < s.length(); i++) {
            if (chars.indexOf(s.charAt(i)) >= 0) {
                return i;
            }
        }
        return -1;
    }
}
