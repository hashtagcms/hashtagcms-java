package org.hashtagcms.api.gateway;

import java.util.List;
import java.util.Map;

/**
 * What visitors send: the contact form, newsletter sign-ups, comments and page views. The frontend validates the
 * input first ({@code PublicFormRules}); these calls only store it. A failure to store throws an exception.
 */
public interface InteractionGateway {

    /** Stores a contact form message for the site; {@code comment} is already sanitised by the frontend. */
    void saveContact(String site, String name, String email, String phone, String comment);

    /** Subscribes an email to the site's newsletter. Subscribing twice keeps one subscription and is not an error. */
    void subscribe(String site, String email);

    /**
     * The site's comments on a category and/or page, ordered by id, with PHP's keys ({@code Comment::toArray}):
     * {@code id}, {@code parent_id}, {@code name}, {@code comment}, {@code category_id}, {@code page_id},
     * {@code user_id} and {@code created_at}. Empty when neither a category nor a page is given.
     */
    List<Map<String, Object>> comments(String site, Long categoryId, Long pageId, boolean newestFirst);

    /**
     * Stores a comment. Unlike the other calls, a failure to store is returned, not thrown, because PHP's answer
     * still carries the site id and the comment count.
     *
     * @param userId the signed-in visitor's id, or {@code null} for a guest
     */
    CommentResult saveComment(String site, CommentInput comment, Long userId);

    /** Counts one view of a category or page. {@code type} is {@code category} or {@code page}. */
    void recordView(String type, long id);

    /** A comment as the visitor sent it; {@code comment} is already sanitised by the frontend. */
    record CommentInput(String name, String email, String comment, Long categoryId, Long pageId, Long parentId) {
    }

    /**
     * The outcome of {@link #saveComment}.
     *
     * @param siteId the id of the site the comment belongs to
     * @param error  why it was not stored, or {@code null} when it was
     * @param count  the total number of comments (PHP {@code Comment::count()})
     */
    record CommentResult(Long siteId, String error, long count) {
        public boolean saved() {
            return error == null;
        }
    }
}
