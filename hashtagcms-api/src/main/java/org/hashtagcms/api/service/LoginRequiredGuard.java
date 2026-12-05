package org.hashtagcms.api.service;

import tools.jackson.databind.ObjectMapper;
import org.hashtagcms.api.dto.ContentResponse;
import org.hashtagcms.api.dto.HookDataWithModule;
import org.hashtagcms.api.dto.ModuleData;
import org.hashtagcms.api.dto.ThemeData;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;

/**
 * Keeps login-required content out of public API responses.
 *
 * <p>A category with {@code required_login = 1}, or a page (the SEO module's row) that requires login, makes
 * {@code isLoginRequired} true. The frontend sends anonymous visitors to the login page, but
 * {@code /api/.../load-data} is public, so without this the same content was readable by
 * calling the API directly. For an anonymous caller the response keeps its flags and metadata
 * (so a client can still redirect to login) but loses the module data and the rendered html.</p>
 *
 * <p>A caller is trusted when it is signed in (session or bearer token), or when it sends
 * {@value #INTERNAL_KEY_HEADER} matching {@code htcms.api.internal-key}. The remote-mode frontend
 * sends that key, since it checks the visitor's login itself.</p>
 */
public final class LoginRequiredGuard {

    public static final String INTERNAL_KEY_HEADER = "X-Htcms-Internal-Key";

    private LoginRequiredGuard() {
    }

    /** True when the current caller may see login-required content. */
    public static boolean isTrusted(HttpServletRequest request, String internalKey) {
        Authentication a = SecurityContextHolder.getContext().getAuthentication();
        if (a != null && a.isAuthenticated() && !(a instanceof AnonymousAuthenticationToken)) {
            return true;
        }
        if (internalKey == null || internalKey.isBlank() || request == null) {
            return false;
        }
        String sent = request.getHeader(INTERNAL_KEY_HEADER);
        return sent != null && MessageDigest.isEqual(
                sent.getBytes(StandardCharsets.UTF_8), internalKey.getBytes(StandardCharsets.UTF_8));
    }

    /**
     * The response to send: {@code data} itself when it isn't login-required or the caller is
     * trusted, otherwise a copy without module data and html (the original may be a cached
     * instance, so it is never modified).
     */
    public static ContentResponse protect(ContentResponse data, boolean trusted, ObjectMapper objectMapper) {
        if (data == null || trusted || !Boolean.TRUE.equals(data.getIsLoginRequired())) {
            return data;
        }
        ContentResponse copy = objectMapper.convertValue(data, ContentResponse.class);
        copy.setHtml(null);
        ThemeData theme = copy.getMetaData() != null ? copy.getMetaData().getTheme() : null;
        if (theme != null) {
            strip(theme.getModules());
            if (theme.getHooks() != null) {
                for (HookDataWithModule hook : theme.getHooks()) {
                    if (hook != null) {
                        strip(hook.getModules());
                    }
                }
            }
        }
        return copy;
    }

    private static void strip(List<ModuleData> modules) {
        if (modules == null) {
            return;
        }
        for (ModuleData m : modules) {
            if (m != null) {
                m.setData(null);
                m.setServiceData(null);
                m.setQueryData(null);
            }
        }
    }
}
