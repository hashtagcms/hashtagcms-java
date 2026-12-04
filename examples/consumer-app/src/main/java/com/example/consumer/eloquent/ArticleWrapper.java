package com.example.consumer.eloquent;

import com.example.consumer.model.Article;
import org.hashtagcms.admin.cmsmodel.SiteWrapper;
import org.hashtagcms.core.annotations.EloquentModel;
import org.hashtagcms.core.eloquent.EloquentWrapper;

/**
 * Eloquent wrapper for {@link Article}, demonstrating how consuming applications
 * extend the Eloquent query layer, declare relations to shipped CMS models (e.g. {@link SiteWrapper}),
 * and leverage soft deletes and fluent query building.
 */
@EloquentModel
public class ArticleWrapper extends EloquentWrapper<Article> {

    public ArticleWrapper(SiteWrapper siteWrapper) {
        super(Article.class);
        super.belongsTo("site", siteWrapper);
        super.enableSoftDelete();
    }
}
