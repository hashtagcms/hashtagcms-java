package org.hashtagcms.core.session;

import jakarta.servlet.http.HttpSession;
import jakarta.servlet.http.HttpSessionEvent;
import jakarta.servlet.http.HttpSessionListener;
import org.hashtagcms.support.security.CmsPrincipal;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * With {@code htcms.session.store=memory}: keeps a handle on this server's live sessions, so "log out other devices"
 * can end a user's other sessions here. Sessions on other servers are not reached; that needs the database store.
 */
public class MemorySessionTracker implements HttpSessionListener {

    private final Map<String, HttpSession> sessions = new ConcurrentHashMap<>();

    @Override
    public void sessionCreated(HttpSessionEvent event) {
        sessions.put(event.getSession().getId(), event.getSession());
    }

    @Override
    public void sessionDestroyed(HttpSessionEvent event) {
        sessions.values().remove(event.getSession());
    }

    /** Ends every session on this server signed in as {@code userId}, except {@code keepId}; returns how many. */
    public int endOtherSessionsOf(Long userId, String keepId) {
        if (userId == null) {
            return 0;
        }
        int ended = 0;
        for (Map.Entry<String, HttpSession> e : sessions.entrySet()) {
            HttpSession session = e.getValue();
            try {
                // By the session's own id: sign-in changes it, so the map key may be an older one.
                if (session.getId().equals(keepId)) {
                    continue;
                }
                if (userId.equals(userIdOf(session))) {
                    session.invalidate();
                    ended++;
                }
            } catch (IllegalStateException alreadyInvalid) {
                sessions.remove(e.getKey());
            }
        }
        return ended;
    }

    private static Long userIdOf(HttpSession session) {
        Object context = session.getAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY);
        if (context instanceof SecurityContext securityContext) {
            Authentication auth = securityContext.getAuthentication();
            if (auth != null && auth.getPrincipal() instanceof CmsPrincipal principal) {
                return principal.getUserId();
            }
        }
        return null;
    }
}
