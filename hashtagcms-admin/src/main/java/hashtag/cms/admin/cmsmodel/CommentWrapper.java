package hashtag.cms.admin.cmsmodel;

import hashtag.cms.core.annotations.EloquentModel;
import hashtag.cms.core.eloquent.EloquentWrapper;
import hashtag.cms.core.model.Comment;

@EloquentModel
public class CommentWrapper extends EloquentWrapper<Comment> {

    public CommentWrapper(CategoryWrapper categoryWrapper, PageWrapper pageWrapper) {
        super(Comment.class);
        super.enableSiteScope();
        super.belongsTo("category", categoryWrapper);
        super.belongsTo("content", pageWrapper);
        super.enableSoftDelete();
    }
}
