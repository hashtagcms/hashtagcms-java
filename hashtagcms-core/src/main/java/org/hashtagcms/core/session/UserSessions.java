package org.hashtagcms.core.session;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.hashtagcms.support.security.CmsPrincipal;
import org.hashtagcms.support.security.CmsRememberMeServices;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import java.security.SecureRandom;
import java.util.Base64;

/**
 * "Log out other devices" for the signed-in user (like Laravel's {@code Auth::logoutOtherDevices}): ends the user's
 * other sessions and gives them a new {@code users.remember_token}, which every remember-me cookie is signed with,
 * so no other browser can sign straight back in. The browser that asked stays signed in, its remember-me cookie
 * re-issued. API tokens are left alone.
 */
public class UserSessions implements org.hashtagcms.support.security.OtherDevicesLogout {

    private static final SecureRandom RANDOM = new SecureRandom();

    private final JdbcTemplate jdbc;
    private final DatabaseSessionRepository databaseSessions;
    private final MemorySessionTracker memorySessions;
    private final CmsRememberMeServices rememberMe;

    public UserSessions(JdbcTemplate jdbc, DatabaseSessionRepository databaseSessions,
                        MemorySessionTracker memorySessions, CmsRememberMeServices rememberMe) {
        this.jdbc = jdbc;
        this.databaseSessions = databaseSessions;
        this.memorySessions = memorySessions;
        this.rememberMe = rememberMe;
    }

    /** The signed-in user's id, or null for a guest. */
    public static Long currentUserId() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null && auth.getPrincipal() instanceof CmsPrincipal principal ? principal.getUserId() : null;
    }

    /**
     * Signs the current user out everywhere except this browser.
     *
     * @return how many other sessions were ended, or -1 when nobody is signed in
     */
    @Override
    public int logoutOtherDevices(HttpServletRequest request, HttpServletResponse response) {
        Long userId = currentUserId();
        if (userId == null) {
            return -1;
        }
        HttpSession current = request.getSession(false);
        String keepId = current == null ? null : current.getId();
        jdbc.update("UPDATE users SET remember_token = ? WHERE id = ?", newToken(), userId);
        int ended = 0;
        if (databaseSessions != null) {
            ended += databaseSessions.deleteOtherSessionsOf(userId, keepId);
        }
        if (memorySessions != null) {
            ended += memorySessions.endOtherSessionsOf(userId, keepId);
        }
        if (rememberMe != null) {
            rememberMe.reissueIfPresent(request, response, SecurityContextHolder.getContext().getAuthentication());
        }
        return ended;
    }

    private static String newToken() {
        byte[] buf = new byte[45];
        RANDOM.nextBytes(buf);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(buf).substring(0, 60);
    }
}
