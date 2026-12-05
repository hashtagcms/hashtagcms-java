package org.hashtagcms.admin.config;

import lombok.Builder;
import lombok.Data;
import org.hashtagcms.support.config.DataWhere;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

@Data
@Builder
public class CrudConfig {

    @Builder.Default
    private List<String> joins = new ArrayList<>();

    @Builder.Default
    private List<String> listFields = new ArrayList<>();

    @Builder.Default
    private List<String> actionFields = new ArrayList<>();

    @Builder.Default
    private List<Map<String, Object>> moreActionFields = new ArrayList<>();

    @Builder.Default
    private List<Map<String, Object>> moreActionBarItems = new ArrayList<>();

    @Builder.Default
    private Map<String, Supplier<Object>> extraData = new HashMap<>();

    @Builder.Default
    private Map<String, Supplier<Object>> bindDataWithAddEdit = new HashMap<>();

    @Builder.Default
    private List<DataWhere> dataWhere = new ArrayList<>();

    @Builder.Default
    private long minResults = -1L;
}
