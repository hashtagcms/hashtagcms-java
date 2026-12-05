package com.example.consumer.controller;

import com.example.consumer.eloquent.ArticleWrapper;
import com.example.consumer.model.Article;
import org.hashtagcms.admin.controller.BaseController;
import org.hashtagcms.common.web.HashtagAdminController;
import org.springframework.web.bind.annotation.RequestMapping;

/**
 * Admin controller for the consumer's {@link Article} entity, extending {@link BaseController}.
 * Annotated with {@link HashtagAdminController} so that it is automatically mapped under
 * the configured {@code htcms.admin.prefix} (/admin/article).
 */
@HashtagAdminController("articleAdminController")
@RequestMapping("/article")
public class ArticleAdminController extends BaseController<Article, Long> {

    public ArticleAdminController(ArticleWrapper articleWrapper) {
        super(articleWrapper);
    }

    @Override
    protected void configure() {
        dataFields("id", "title", "author", "created_at");
        dataWith("site");
        actionFields("edit", "delete");
    }
}
