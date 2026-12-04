package org.hashtagcms.core.event;

import org.hashtagcms.core.event.listener.RecordUserVisitListener;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.mockito.Mockito.*;

/** The default UserVisit listener buffers visits and increments read_count on flush. */
class RecordUserVisitListenerTest {

    @Test
    void categoryVisitIncrementsCategoryReadCount() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        RecordUserVisitListener l = new RecordUserVisitListener(jdbc);
        l.onUserVisit(new UserVisitEvent("category", 3L));
        verifyNoInteractions(jdbc); // buffered, not written on the request thread
        l.flush();
        verify(jdbc).update("UPDATE categories SET read_count = read_count + ? WHERE id = ?", 1L, 3L);
    }

    @Test
    void repeatedPageVisitsAreBatchedIntoOneWrite() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        RecordUserVisitListener l = new RecordUserVisitListener(jdbc);
        l.onUserVisit(new UserVisitEvent("page", 8L));
        l.onUserVisit(new UserVisitEvent("page", 8L));
        l.onUserVisit(new UserVisitEvent("page", 8L));
        l.flush();
        verify(jdbc, times(1)).update("UPDATE pages SET read_count = read_count + ? WHERE id = ?", 3L, 8L);
        l.flush();
        verifyNoMoreInteractions(jdbc);
    }

    @Test
    void zeroIntervalWritesSynchronously() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        new RecordUserVisitListener(jdbc, 0).onUserVisit(new UserVisitEvent("page", 5L));
        verify(jdbc).update("UPDATE pages SET read_count = read_count + ? WHERE id = ?", 1L, 5L);
    }

    @Test
    void unknownTypeDoesNothing() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        RecordUserVisitListener l = new RecordUserVisitListener(jdbc);
        l.onUserVisit(new UserVisitEvent("other", 1L));
        l.flush();
        verifyNoInteractions(jdbc);
    }

    @Test
    void flushNeverThrows() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.update(anyString(), any(), any())).thenThrow(new RuntimeException("db down"));
        RecordUserVisitListener l = new RecordUserVisitListener(jdbc);
        l.onUserVisit(new UserVisitEvent("category", 1L));
        // Must swallow — a failing analytics write must not break request handling.
        l.flush();
    }
}
