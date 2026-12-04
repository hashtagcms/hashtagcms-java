package org.hashtagcms.admin.controller;

import org.hashtagcms.common.web.HashtagAdminController;
import org.hashtagcms.admin.cmsmodel.CommentWrapper;
import org.hashtagcms.core.model.Comment;
import org.springframework.web.bind.annotation.RequestMapping;

/**
 * Default {@code /comment} admin controller.
 * Registered as an overridable default bean in {@code AdminAutoConfiguration}.
 */
@HashtagAdminController
@RequestMapping("/comment")
public class CommentController extends BaseController<Comment, Long> {



    public CommentController(CommentWrapper commentWrapper) {
        super(commentWrapper);
    }

    @Override
    protected void configure() {
        dataFields("id", "category.link_rewrite", "content.link_rewrite", "comment", "created_at");
        dataWith("category", "content");
        actionFields("delete");
        showAddButton(false);
    }
}
