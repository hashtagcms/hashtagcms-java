package org.hashtagcms.core.eloquent.scope;

import org.hashtagcms.core.eloquent.ReadQueryBuilder;

@FunctionalInterface
public interface GlobalScope<T> {
    void apply(ReadQueryBuilder<T> builder);
}