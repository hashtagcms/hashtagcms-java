package org.hashtagcms.api.gateway;

import org.hashtagcms.core.event.UserVisitEvent;
import org.hashtagcms.core.model.Comment;
import org.hashtagcms.core.model.Site;
import org.hashtagcms.core.model.Subscriber;
import org.hashtagcms.core.repo.jparepos.CommentRepository;
import org.hashtagcms.core.repo.jparepos.ContactRepository;
import org.hashtagcms.core.repo.jparepos.SiteRepository;
import org.hashtagcms.core.repo.jparepos.SubscriberRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** The database interaction gateway: forms land in the site's rows, comments are site-scoped, views are events. */
class DatabaseInteractionGatewayTest {

    private ContactRepository contacts;
    private SubscriberRepository subscribers;
    private CommentRepository comments;
    private JdbcTemplate jdbc;
    private ApplicationEventPublisher events;
    private DatabaseInteractionGateway gateway;

    @BeforeEach
    void setUp() {
        contacts = mock(ContactRepository.class);
        subscribers = mock(SubscriberRepository.class);
        comments = mock(CommentRepository.class);
        jdbc = mock(JdbcTemplate.class);
        events = mock(ApplicationEventPublisher.class);
        SiteRepository sites = mock(SiteRepository.class);
        Site site = new Site();
        site.setId(4L);
        when(sites.findByContext("acme")).thenReturn(site);
        gateway = new DatabaseInteractionGateway(contacts, subscribers, comments, sites, jdbc, events);
    }

    @Test
    void contactBelongsToTheSiteAndABlankSiteIsSiteOne() {
        gateway.saveContact("acme", "Ann", "a@x.test", "99", "Hi");
        verify(contacts).save(argThat(c -> c.getSiteId() == 4L && "Hi".equals(c.getComment())));
        gateway.saveContact("", "Bo", "b@x.test", null, "Yo");
        verify(contacts).save(argThat(c -> c.getSiteId() == 1L && "Bo".equals(c.getName())));
    }

    @Test
    void aRepeatSubscriptionKeepsOneRow() {
        when(subscribers.countByEmailAndSiteIdAndDeletedAtIsNull("n@x.test", 4L)).thenReturn(0L, 1L);
        gateway.subscribe("acme", "n@x.test");
        gateway.subscribe("acme", "n@x.test");
        verify(subscribers, times(1)).save(argThat((Subscriber s) -> s.getSiteId() == 4L && "newsletter".equals(s.getSubscribedFor())));
    }

    @Test
    void commentsNeedACategoryOrPageAndAreSiteScoped() {
        assertThat(gateway.comments("acme", 0L, null, true)).isEmpty();
        verifyNoInteractions(jdbc);

        when(jdbc.queryForList(anyString(), any(Object[].class))).thenReturn(List.of(Map.of("id", 1L)));
        assertThat(gateway.comments("acme", 2L, 3L, false)).hasSize(1);
        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<Object[]> args = ArgumentCaptor.forClass(Object[].class);
        verify(jdbc).queryForList(sql.capture(), args.capture());
        assertThat(sql.getValue()).contains("FROM comments WHERE site_id = ? AND deleted_at IS NULL")
                .contains("AND category_id = ?").contains("AND page_id = ?").endsWith("ORDER BY id ASC");
        assertThat(args.getValue()).containsExactly(4L, 2L, 3L);
    }

    @Test
    void savedCommentReportsTheSiteAndTheCountOfItsPage() {
        when(jdbc.queryForObject("SELECT COUNT(*) FROM comments WHERE site_id = ? AND page_id = ? AND deleted_at IS NULL",
                Long.class, 4L, 3L)).thenReturn(12L);
        InteractionGateway.CommentResult r = gateway.saveComment("acme",
                new InteractionGateway.CommentInput("Ann", "a@x.test", "Nice", 2L, 3L, null), 9L);
        assertThat(r.saved()).isTrue();
        assertThat(r.siteId()).isEqualTo(4L);
        assertThat(r.count()).isEqualTo(12L);
        verify(comments).save(argThat((Comment c) -> c.getUserId() == 9L && c.getPageId() == 3L && c.getSiteId() == 4L));
    }

    @Test
    void aFailedCommentIsReportedNotThrown() {
        when(comments.save(any())).thenThrow(new IllegalStateException("db down"));
        InteractionGateway.CommentResult r = gateway.saveComment("acme",
                new InteractionGateway.CommentInput("Ann", "a@x.test", "Nice", 2L, 3L, null), null);
        assertThat(r.saved()).isFalse();
        // The visitor never sees the database's own error.
        assertThat(r.error()).isEqualTo(DatabaseInteractionGateway.COMMENT_NOT_SAVED).doesNotContain("db down");
    }

    @Test
    void theCountIsNeverEverySitesComments() {
        gateway.saveComment("acme", new InteractionGateway.CommentInput("Ann", "a@x.test", "Nice", 2L, null, null), null);
        verify(comments, never()).count();
        verify(jdbc).queryForObject("SELECT COUNT(*) FROM comments WHERE site_id = ? AND category_id = ? AND deleted_at IS NULL",
                Long.class, 4L, 2L);
    }

    @Test
    void aViewIsAUserVisitEvent() {
        gateway.recordView("page", 9L);
        verify(events).publishEvent(new UserVisitEvent("page", 9L));
    }
}
