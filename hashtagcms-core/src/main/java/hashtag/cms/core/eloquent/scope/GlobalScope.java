package hashtag.cms.core.eloquent.scope;

import hashtag.cms.core.eloquent.ReadQueryBuilder;

@FunctionalInterface
public interface GlobalScope<T> {
    void apply(ReadQueryBuilder<T> builder);
}