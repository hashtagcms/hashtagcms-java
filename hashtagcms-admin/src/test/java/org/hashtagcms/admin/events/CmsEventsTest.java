package org.hashtagcms.admin.events;

import org.hashtagcms.core.event.CmsDataChanged;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

/** CmsDataChanged: fired after commit, hidden fields left out, only changed old values (PHP parity). */
class CmsEventsTest {

    static class Thing {
        private Long id = 5L;
        private String name = "Poona";
        private Long siteId = 2L;
        private String password = "hash";
        private Byte publishStatus = 1;
        private List<String> tags = List.of("x");
    }

    @SuppressWarnings("unchecked")
    private CmsEvents events(List<Object> published) {
        ApplicationEventPublisher publisher = published::add;
        return new CmsEvents(publisher, mock(ObjectProvider.class));
    }

    @Test
    void snapshotKeepsSimpleColumnsInSnakeCase() {
        Map<String, Object> snap = CmsEvents.snapshot(new Thing());
        assertThat(snap).containsEntry("name", "Poona").containsEntry("site_id", 2L).containsEntry("publish_status", (byte) 1)
                .doesNotContainKey("tags");
    }

    @Test
    void beforeHoldsOnlyTheChangedFields() {
        Map<String, Object> old = CmsEvents.snapshot(new Thing());
        Map<String, Object> posted = new LinkedHashMap<>();
        posted.put("name", "Pune");
        posted.put("site_id", "2");
        posted.put("publish_status", "1");
        assertThat(CmsEvents.changedBefore(old, posted)).containsExactly(Map.entry("name", "Poona"));
        posted.put("name", "Poona");
        assertThat(CmsEvents.changedBefore(old, posted)).isNull();
    }

    @Test
    void hiddenFieldsNeverGoOutAndSiteIdIsPickedUp() {
        List<Object> published = new ArrayList<>();
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("name", "Pune");
        data.put("password", "secret");
        data.put("_csrf", "t");
        data.put("site_id", 2);
        events(published).admin(CmsDataChanged.UPDATED, "city", 5L, data, CmsEvents.snapshot(new Thing()), null);
        CmsDataChanged e = (CmsDataChanged) published.get(0);
        assertThat(e.data()).containsKeys("name", "site_id").doesNotContainKeys("password", "_csrf");
        assertThat(e.before()).doesNotContainKey("password");
        assertThat(e.siteId()).isEqualTo(2L);
        assertThat(e.is("city", "updated")).isTrue();
        assertThat(e.is("page")).isFalse();
        assertThat(e.toPayload()).containsEntry("event", "cms.data.changed").containsEntry("resource", "city")
                .containsEntry("site_id", 2L).containsKey("occurred_at");
    }

    @Test
    void insideATransactionItWaitsForTheCommit() {
        List<Object> published = new ArrayList<>();
        TransactionSynchronizationManager.initSynchronization();
        try {
            events(published).admin(CmsDataChanged.DELETED, "city", 5L, null, Map.of("name", "Pune"), null);
            assertThat(published).isEmpty();
            for (TransactionSynchronization s : TransactionSynchronizationManager.getSynchronizations()) s.afterCommit();
            assertThat(published).hasSize(1);
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    void aFailingListenerDoesNotBreakTheSave() {
        ApplicationEventPublisher boom = e -> { throw new IllegalStateException("listener down"); };
        @SuppressWarnings("unchecked")
        CmsEvents events = new CmsEvents(boom, mock(ObjectProvider.class));
        events.admin(CmsDataChanged.CREATED, "city", 1L, Map.of("name", "x"), null, null); // no exception
    }
}
