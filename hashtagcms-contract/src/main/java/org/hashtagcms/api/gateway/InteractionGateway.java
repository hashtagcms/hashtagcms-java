package org.hashtagcms.api.gateway;

import java.util.List;
import java.util.Map;

/**
 * What visitors send: the contact form, newsletter sign-ups, comments and page views. The frontend validates the
 * input first ({@code PublicFormRules}); these calls only store it. A failure to store throws an exception.
 */
public interface InteractionGateway {

    /** Stores a contact form message for the site. */
    void saveContact(String site, String name, String email, String phone, String comment);

    /** Subscribes an email to the site's newsletter. Subscribing twice keeps one subscription and is not an error. */
    void subscribe(String site, String email);

    /**
     * The site's comments on a category and/or page, oldest or newest first, with the keys {@code id},
     * {@code parentId}, {@code name}, {@code comment}, {@code categoryId}, {@code pageId}, {@code userId} and
     * {@code createdAt}. Empty when neither a category nor a page is given.
     */
    List<Map<String, Object>> comments(String site, Long categoryId, Long pageId, boolean newestFirst);

    /**
     * Stores a comment.
     *
     * @param userId the signed-in visitor's id, or {@code null} for a guest
     * @return the number of comments on the same category and page, the new one included
     */
    long saveComment(String site, CommentInput comment, Long userId);

    /** Counts one view of a category or page. {@code type} is {@code category} or {@code page}. */
    void recordView(String type, long id);

    /** A comment as the visitor sent it. */
    record CommentInput(String name, String email, String comment, Long categoryId, Long pageId, Long parentId) {
    }
}
