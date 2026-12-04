package org.hashtagcms.admin.cmsmodel;

import org.hashtagcms.core.annotations.EloquentModel;
import org.hashtagcms.core.eloquent.EloquentWrapper;
import org.hashtagcms.core.model.Comment;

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
