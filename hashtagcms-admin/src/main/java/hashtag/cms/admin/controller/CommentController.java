package hashtag.cms.admin.controller;

import hashtag.cms.common.web.HashtagAdminController;
import hashtag.cms.admin.cmsmodel.CommentWrapper;
import hashtag.cms.core.model.Comment;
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
