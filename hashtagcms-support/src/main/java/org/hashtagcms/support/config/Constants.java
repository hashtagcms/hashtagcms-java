package org.hashtagcms.support.config;


import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

// TODO: Make this only visible to admin module.
public class Constants {
    public static final String LANG_DATA = "langData";
    public static final Long DEFAULT_SITE_ID = 1L;
    public static final Long DEFAULT_LANG_ID = 1L;

    public static final String UPDATED_AT = "updated_at";
    public static final String CREATED_AT = "created_at";

    public static final String PIVOT = "pivot";
    public static final String HTTP_METHODS_MAP = "httpMethodsMap";

    public static class FieldNames {
        public static final String DATA_WITH = "dataWith";
        public static final String DATA_FIELDS = "dataFields";
        public static final String DATA_SOURCE = "dataSource";
        public static final String SUPPORTED_LANGS = "supportedLangs";
        public static final String HAS_LANG_METHOD = "hasLangMethod";
        public static final String PAGINATOR = "paginator";
        public static final String BIND_DATA_WITH_ADD_EDIT = "bindDataWithAddEdit";
        public static final String EXTRA_DATA = "extraData";
        public static final String DATA_WHERE = "dataWhere";
        public static final String ACTION_FIELDS = "actionFields";
        public static final String MIN_RESULTS = "minResults";
        public static final String FIELDS_NAME = "fieldsName";
        public static final String MORE_ACTION_FIELDS = "moreActionFields";
        public static final String MORE_ACTION_BAR_ITEMS = "moreActionBarItems";
        public static final String USER_RIGHTS = "user_rights";
        public static final String ALL_MODULES = "allModules";
        public static final String MODULE_ALLOWED = "moduleAllowed";
    }

    public static final Map<String, Supplier<Object>> SUPPLIER_MAP_EMPTY = new HashMap<>();
    public static final List<DataWhere> DEFAULT_DATA_WHERE = new ArrayList<DataWhere>();

    public static final String USER_NAME = "username";
    public static final String HTTP_CLIENT_BEAN = "httpClientBean";

    public static final String DATA = "data";
    public static final String PARAM = "param";

    public static final String ID = "id";

}
