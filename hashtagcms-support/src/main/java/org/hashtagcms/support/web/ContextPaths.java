package org.hashtagcms.support.web;

/**
 * Normalises the servlet context path and URL prefixes so they can be joined safely.
 * <p>
 * {@code server.servlet.context-path} may be configured as {@code /}, blank or with a
 * trailing slash. Concatenating that raw value produces {@code //admin}, which browsers
 * read as a protocol-relative URL to a host named {@code admin}. Always pass the value
 * through {@link #normalize(String)} before building links.
 */
public final class ContextPaths {

    private ContextPaths() {
    }

    /**
     * Returns {@code ""} for a root context ({@code null}, blank or {@code /}); otherwise the
     * path with exactly one leading slash and no trailing slash, e.g. {@code /hashtag-cms}.
     */
    public static String normalize(String path) {
        if (path == null) {
            return "";
        }
        String p = path.trim();
        while (p.endsWith("/")) {
            p = p.substring(0, p.length() - 1);
        }
        if (p.isEmpty()) {
            return "";
        }
        return p.startsWith("/") ? p : "/" + p;
    }

    /** Joins normalised segments, e.g. {@code join("/", "/admin")} gives {@code /admin}. */
    public static String join(String... segments) {
        StringBuilder sb = new StringBuilder();
        for (String s : segments) {
            sb.append(normalize(s));
        }
        return sb.toString();
    }
}
