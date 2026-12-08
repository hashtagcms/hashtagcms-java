package org.hashtagcms.support.web;

/**
 * Checks user-supplied redirect targets (the {@code redirect} parameter after login or
 * registration) so they can only point inside this application.
 */
public final class SafeRedirects {

    private SafeRedirects() {
    }

    /**
     * True for an app-relative path such as {@code /blog?page=2}. Rejects absolute URLs,
     * protocol-relative {@code //host}, and {@code /\host}, which browsers treat as
     * {@code //host}, as well as backslashes and control characters anywhere in the value.
     */
    public static boolean isSafeRelative(String url) {
        if (url == null || url.isEmpty() || url.charAt(0) != '/') {
            return false;
        }
        if (url.length() > 1 && (url.charAt(1) == '/' || url.charAt(1) == '\\')) {
            return false;
        }
        for (int i = 0; i < url.length(); i++) {
            char c = url.charAt(i);
            if (c == '\\' || c < 0x20 || c == 0x7f) {
                return false;
            }
        }
        try {
            java.net.URI uri = new java.net.URI(url);
            return uri.getScheme() == null && uri.getHost() == null && uri.getRawAuthority() == null;
        } catch (java.net.URISyntaxException e) {
            return false;
        }
    }

    /**
     * The URL when it is absolute and has the request's scheme, host and port, else null. For the
     * {@code Referer} header, which a cross-site request controls.
     */
    public static String sameOriginOrNull(jakarta.servlet.http.HttpServletRequest request, String url) {
        if (url == null || url.isBlank() || request == null) {
            return null;
        }
        try {
            java.net.URI uri = java.net.URI.create(url);
            if (uri.getHost() == null || uri.getScheme() == null) {
                return null;
            }
            int port = uri.getPort() != -1 ? uri.getPort() : ("https".equalsIgnoreCase(uri.getScheme()) ? 443 : 80);
            boolean same = uri.getScheme().equalsIgnoreCase(request.getScheme())
                    && uri.getHost().equalsIgnoreCase(request.getServerName())
                    && port == request.getServerPort();
            return same ? url : null;
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /**
     * True for the login page itself, with or without a lang/platform prefix or query
     * ({@code /login}, {@code /en/web/login?x=1}). After signing in, sending someone there is
     * pointless, and for a guest on a page that thinks it needs a login it is a loop.
     */
    public static boolean isLoginPage(String url) {
        if (url == null) {
            return false;
        }
        String path = url;
        int cut = path.indexOf('?');
        if (cut >= 0) path = path.substring(0, cut);
        cut = path.indexOf('#');
        if (cut >= 0) path = path.substring(0, cut);
        while (path.length() > 1 && path.endsWith("/")) path = path.substring(0, path.length() - 1);
        return path.equals("/login") || path.endsWith("/login");
    }
}
