package org.hashtagcms.api.gateway;

import org.hashtagcms.core.event.UserVisitEvent;
import org.hashtagcms.core.model.Comment;
import org.hashtagcms.core.model.Contact;
import org.hashtagcms.core.model.Subscriber;
import org.hashtagcms.core.repo.jparepos.CommentRepository;
import org.hashtagcms.core.repo.jparepos.ContactRepository;
import org.hashtagcms.core.repo.jparepos.SiteRepository;
import org.hashtagcms.core.repo.jparepos.SubscriberRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * {@link InteractionGateway} for a frontend in the same process as the API: stores forms with the API's repositories
 * and publishes page views as {@link UserVisitEvent}s (PHP's {@code UserVisit} event).
 */
@lombok.extern.slf4j.Slf4j
public class DatabaseInteractionGateway implements InteractionGateway {

    private final ContactRepository contactRepository;
    private final SubscriberRepository subscriberRepository;
    private final CommentRepository commentRepository;
    private final JdbcTemplate jdbcTemplate;
    private final ApplicationEventPublisher eventPublisher;
    private final DatabaseSites sites;

    public DatabaseInteractionGateway(ContactRepository contactRepository, SubscriberRepository subscriberRepository,
                                      CommentRepository commentRepository, SiteRepository siteRepository,
                                      JdbcTemplate jdbcTemplate, ApplicationEventPublisher eventPublisher) {
        this.contactRepository = contactRepository;
        this.subscriberRepository = subscriberRepository;
        this.commentRepository = commentRepository;
        this.jdbcTemplate = jdbcTemplate;
        this.eventPublisher = eventPublisher;
        this.sites = new DatabaseSites(siteRepository);
    }

    @Override
    public void saveContact(String site, String name, String email, String phone, String comment) {
        contactRepository.save(Contact.builder()
                .siteId(sites.id(site)).name(name).email(email).phone(phone).comment(comment)
                .build());
    }

    @Override
    public void subscribe(String site, String email) {
        long siteId = sites.id(site);
        if (subscriberRepository.countByEmailAndSiteIdAndDeletedAtIsNull(email, siteId) == 0) {
            subscriberRepository.save(Subscriber.builder().siteId(siteId).email(email).subscribedFor("newsletter").build());
        }
    }

    @Override
    public List<Map<String, Object>> comments(String site, Long categoryId, Long pageId, boolean newestFirst) {
        boolean byCategory = categoryId != null && categoryId > 0;
        boolean byPage = pageId != null && pageId > 0;
        if (!byCategory && !byPage) return Collections.emptyList();
        StringBuilder sql = new StringBuilder(
                "SELECT id, parent_id, name, comment, category_id, page_id, user_id, created_at "
                        + "FROM comments WHERE site_id = ? AND deleted_at IS NULL");
        List<Object> args = new ArrayList<>();
        args.add(sites.id(site));
        if (byCategory) { sql.append(" AND category_id = ?"); args.add(categoryId); }
        if (byPage) { sql.append(" AND page_id = ?"); args.add(pageId); }
        sql.append(" ORDER BY id ").append(newestFirst ? "DESC" : "ASC");
        return jdbcTemplate.queryForList(sql.toString(), args.toArray());
    }

    @Override
    public CommentResult saveComment(String site, CommentInput c, Long userId) {
        long siteId = sites.id(site);
        String error = null;
        try {
            commentRepository.save(Comment.builder()
                    .siteId(siteId).name(c.name()).email(c.email()).comment(c.comment())
                    .categoryId(c.categoryId()).pageId(c.pageId()).parentId(c.parentId()).userId(userId)
                    .build());
        } catch (RuntimeException e) {
            log.error("Comment could not be saved: {}", e.getMessage());
            error = e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName();
        }
        return new CommentResult(siteId, error, commentRepository.count());
    }

    @Override
    public void recordView(String type, long id) {
        eventPublisher.publishEvent(new UserVisitEvent(type, id));
    }
}
