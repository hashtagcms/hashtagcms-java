package org.hashtagcms.admin.baseoperations.dto;

import org.hashtagcms.core.eloquent.EloquentWrapper;
import org.hashtagcms.core.annotations.EloquentModel;
import org.hashtagcms.support.config.DataWhere;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;

public record ListingInfo<T>(
        Class<T>                         dataSourceClass,
        List<Object>                     dataFields,
        List<String>                     dataWith,
        List<String>                     actionFields,
        List<DataWhere>                  dataWhere,
        Map<String, Supplier<Object>>    extraData,
        String                           basePath2,
        long                             minResults,
        List<Map<String, Object>>        moreActionFields,
        List<Map<String, Object>>        moreActionBarItems,
        String                           moduleName,
        EloquentWrapper<T>               dataSource
) {
    /**
     * Compact Constructor for Strict Validation.
     * If any field is missing (null), it throws a NullPointerException immediately.
     */
    public ListingInfo {
//        Objects.requireNonNull(dataSourceClass, "dataSourceClass is mandatory");
        Objects.requireNonNull(dataFields, "dataFields cannot be null");
        Objects.requireNonNull(dataWith, "dataWith cannot be null");
        Objects.requireNonNull(actionFields, "actionFields cannot be null");
        Objects.requireNonNull(dataWhere, "dataWhere cannot be null");
        Objects.requireNonNull(extraData, "extraData cannot be null");
        Objects.requireNonNull(basePath2, "basePath2 cannot be null");
        Objects.requireNonNull(moreActionFields, "moreActionFields cannot be null");
        Objects.requireNonNull(moreActionBarItems, "moreActionBarItems cannot be null");
        Objects.requireNonNull(moduleName, "moduleName cannot be null");
    }
}