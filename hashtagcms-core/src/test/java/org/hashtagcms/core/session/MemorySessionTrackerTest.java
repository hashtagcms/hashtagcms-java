package org.hashtagcms.core.session;

import jakarta.servlet.http.HttpSessionEvent;
import org.hashtagcms.support.security.CmsPrincipal;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextImpl;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** "Log out other devices" with htcms.session.store=memory. */
class MemorySessionTrackerTest {

    private record Principal(Long getUserId) implements CmsPrincipal {
        public String getDisplayName() { return null; }
        public boolean isStaff() { return false; }
    }

    private static MockHttpSession session(MemorySessionTracker tracker, Long userId) {
        MockHttpSession s = new MockHttpSession();
        if (userId != null) {
            s.setAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY, new SecurityContextImpl(
                    new UsernamePasswordAuthenticationToken(new Principal(userId), null, List.of())));
        }
        tracker.sessionCreated(new HttpSessionEvent(s));
        return s;
    }

    @Test
    void endsOnlyThatUsersOtherSessions() {
        MemorySessionTracker tracker = new MemorySessionTracker();
        MockHttpSession mine = session(tracker, 42L);
        MockHttpSession myPhone = session(tracker, 42L);
        MockHttpSession other = session(tracker, 7L);
        MockHttpSession guest = session(tracker, null);

        assertEquals(1, tracker.endOtherSessionsOf(42L, mine.getId()));
        assertFalse(mine.isInvalid());
        assertTrue(myPhone.isInvalid());
        assertFalse(other.isInvalid());
        assertFalse(guest.isInvalid());
    }

    @Test
    void keepsTheCurrentSessionAfterItsIdChanged() {
        MemorySessionTracker tracker = new MemorySessionTracker();
        MockHttpSession mine = session(tracker, 42L);
        mine.changeSessionId(); // sign-in changes the id; the tracker still holds the old key
        assertEquals(0, tracker.endOtherSessionsOf(42L, mine.getId()));
        assertFalse(mine.isInvalid());
    }
}
