package hashtag.cms.core.event;

import hashtag.cms.core.event.listener.RecordUserVisitListener;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.mockito.Mockito.*;

/** The default UserVisit listener increments read_count for the right table. */
class RecordUserVisitListenerTest {

    @Test
    void categoryVisitIncrementsCategoryReadCount() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        new RecordUserVisitListener(jdbc).onUserVisit(new UserVisitEvent("category", 3L));
        verify(jdbc).update("UPDATE categories SET read_count = read_count + 1 WHERE id = ?", 3L);
    }

    @Test
    void pageVisitIncrementsPageReadCount() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        new RecordUserVisitListener(jdbc).onUserVisit(new UserVisitEvent("page", 8L));
        verify(jdbc).update("UPDATE pages SET read_count = read_count + 1 WHERE id = ?", 8L);
    }

    @Test
    void unknownTypeDoesNothing() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        new RecordUserVisitListener(jdbc).onUserVisit(new UserVisitEvent("other", 1L));
        verifyNoInteractions(jdbc);
    }

    @Test
    void listenerNeverThrows() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.update(anyString(), any(Object.class))).thenThrow(new RuntimeException("db down"));
        // Must swallow — a failing analytics write must not break request handling.
        new RecordUserVisitListener(jdbc).onUserVisit(new UserVisitEvent("category", 1L));
    }
}
