package org.hashtagcms.admin.baseoperations;

import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;
import org.hashtagcms.admin.baseoperations.dto.DataField;
import org.hashtagcms.admin.baseoperations.dto.ListingInfo;
import org.hashtagcms.core.eloquent.ReadQueryBuilder;
import org.hashtagcms.admin.config.AdminUiConfig;
import org.hashtagcms.support.config.Constants;
import org.hashtagcms.support.config.DataWhere;
import org.hashtagcms.core.dto.CMSModuleDTO;
import org.hashtagcms.core.dto.Paginator;
import org.hashtagcms.support.exceptions.CustomServiceException;
import org.hashtagcms.core.model.Lang;
import org.hashtagcms.core.model.SiteLang;
import org.hashtagcms.core.repo.jparepos.CMSModulesRepository;
import org.hashtagcms.core.repo.jparepos.SiteLangRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.*;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.stream.Collectors;

import static org.hashtagcms.core.repo.helper.PaginationUtil.addPagination;

@Service
@Slf4j
public class ListingOperations<T, ID> {

    @Autowired
    private AdminUiConfig uiConfig;

    @Autowired
    private SiteLangRepository siteLangRepository;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private CMSModulesRepository cmsModulesRepository;

    @Autowired
    private UserOperations userOperations;

    /**
     * Listing page size: the admin's choice from {@code ?records_per_page=} (kept in the session), else
     * {@code htcms.admin.pagination.items-per-page}.
     */
    long perPage() {
        try {
            var attrs = org.springframework.web.context.request.RequestContextHolder.getRequestAttributes();
            if (attrs instanceof org.springframework.web.context.request.ServletRequestAttributes sa) {
                var session = sa.getRequest().getSession(false);
                Object v = session != null
                        ? session.getAttribute(org.hashtagcms.admin.config.AdminPermissionInterceptor.RECORDS_PER_PAGE) : null;
                if (v instanceof Number n && n.longValue() > 0) return n.longValue();
            }
        } catch (IllegalStateException ignored) {
            // no request
        }
        return uiConfig.getLimit();
    }

    /**
     * Main entry point for listing data
     */
    public Map<String, Object> indexV3(ListingInfo<T> info, Long page) {
        if (info.dataFields().isEmpty()) return createResponse(List.of(), 0L, info, null, page);

        List<String> selectColumns = extractSelectColumns(info.dataFields());

        ReadQueryBuilder<T> readQueryBuilder = info.dataSource()
                .read()
                .with(info.dataWith())
                .select(selectColumns)
                .orderByDesc(Constants.ID)
                .limit(perPage())
                .offset((page - 1) * perPage());

        readQueryBuilder = applyDataWhere(readQueryBuilder, info.dataWhere());
        readQueryBuilder = applyContributorFilter(readQueryBuilder, info);

        var rows = readQueryBuilder.get();
        long count = readQueryBuilder.totalCount();

        return createResponse(rows, count, info, null, page);
    }

    /**
     * Every row of the module for the CSV download (PHP {@code Downloader::download}): all
     * columns plus the module's relations, with the same site scope, {@code dataWhere} and
     * contributor filter as the listing. Hidden columns (password hashes, tokens) are dropped.
     */
    public List<Map<String, Object>> exportRows(ListingInfo<T> info) {
        if (info.dataSource() == null) return List.of();
        ReadQueryBuilder<T> builder = info.dataSource().read().with(info.dataWith()).orderBy(Constants.ID); // PHP: oldest first
        builder = applyDataWhere(builder, info.dataWhere());
        builder = applyContributorFilter(builder, info);
        return builder.get();
    }

    /**
     * Search using ReadQueryBuilder (V3)
     */
    public Map<String, Object> searchV3(ListingInfo<T> info, Map<String, String> query, Long page) {
        if (info.dataFields().isEmpty()) return createResponse(List.of(), 0L, info, null, page);

        List<String> selectColumns = extractSelectColumns(info.dataFields());

        ReadQueryBuilder<T> readQueryBuilder = info.dataSource()
                .read()
                .with(info.dataWith())
                .select(selectColumns)
                .orderByDesc(Constants.ID)
                .limit(perPage())
                .offset((page - 1) * perPage());

        readQueryBuilder = applyDataWhere(readQueryBuilder, info.dataWhere());
        readQueryBuilder = applyContributorFilter(readQueryBuilder, info);

        if (query != null && query.containsKey("f") && query.containsKey("o") && query.containsKey("q")) {
            readQueryBuilder = addSearchQuery(readQueryBuilder, query, info);
        }

        var rows = readQueryBuilder.get();
        long count = readQueryBuilder.totalCount();

        return createResponse(rows, count, info, query, page);
    }

    private ReadQueryBuilder<T> addSearchQuery(final ReadQueryBuilder<T> readQueryBuilder, final Map<String, String> query,
                                               final ListingInfo<T> info) {
        String operation = query.get("o");
        String field = query.get("f");
        String value = query.get("q");

        if (operation == null) {
            operation = "%like%";
        }
        // Same rules as PHP AdminBaseModel::searchData: the field is a plain column or
        // relation.column, and the value is always bound as a parameter by the builder.
        if (field == null || !field.matches("[A-Za-z_][A-Za-z0-9_]*(\\.[A-Za-z_][A-Za-z0-9_]*)?")) {
            throw new IllegalArgumentException("Invalid search field.");
        }
        field = searchableColumn(field, info);
        return switch (operation.toLowerCase()) {
            case "=" -> readQueryBuilder.where(field, org.hashtagcms.core.eloquent.Operator.EQUALS, value);
            case "!=", "<>" -> readQueryBuilder.where(field, org.hashtagcms.core.eloquent.Operator.NOT_EQUALS, value);
            case ">" -> readQueryBuilder.where(field, org.hashtagcms.core.eloquent.Operator.GREATER_THAN, value);
            case "<" -> readQueryBuilder.where(field, org.hashtagcms.core.eloquent.Operator.LESS_THAN, value);
            case ">=" -> readQueryBuilder.where(field, org.hashtagcms.core.eloquent.Operator.GREATER_THAN_OR_EQUAL, value);
            case "<=" -> readQueryBuilder.where(field, org.hashtagcms.core.eloquent.Operator.LESS_THAN_OR_EQUAL, value);
            case "like%" -> readQueryBuilder.where(field, org.hashtagcms.core.eloquent.Operator.LIKE, value + "%");
            case "%like" -> readQueryBuilder.where(field, org.hashtagcms.core.eloquent.Operator.LIKE, "%" + value);
            case "%like%", "like" -> readQueryBuilder.where(field, org.hashtagcms.core.eloquent.Operator.LIKE, "%" + value + "%");
            case "not like" -> readQueryBuilder.where(field, org.hashtagcms.core.eloquent.Operator.NOT_LIKE, value);
            default -> throw new IllegalArgumentException("Invalid operation: " + operation);
        };
    }

    /**
     * Only the columns the listing shows can be searched, so the search box can't be used to
     * probe columns that are never displayed (password hashes, tokens). Accepts a listed
     * column ({@code name}, {@code roles.name}) or its alias ({@code role} for
     * {@code roles.name as role}) and returns the column to filter on.
     */
    static <T> String searchableColumn(String field, ListingInfo<T> info) {
        if (info != null && info.dataSource() != null && info.dataSource().isHidden(field)) {
            throw new IllegalArgumentException("Invalid search field.");
        }
        if (info != null && info.dataSource() != null && info.dataSource().getPrimaryKeys() != null
                && info.dataSource().getPrimaryKeys().stream().anyMatch(field::equalsIgnoreCase)) {
            return field; // the search bar's default field
        }
        List<?> fields = info != null ? info.dataFields() : null;
        if (fields == null || fields.isEmpty()) {
            throw new IllegalArgumentException("Invalid search field.");
        }
        for (Object f : fields) {
            String key = extractColumnKey(f);
            if (key == null) continue;
            if ("*".equals(key)) {
                return field;
            }
            String[] parts = key.split("(?i)\\s+as\\s+", 2);
            String column = parts[0].trim();
            String alias = parts.length > 1 ? parts[1].trim() : null;
            if (column.equalsIgnoreCase(field) || (alias != null && alias.equalsIgnoreCase(field))) {
                return column;
            }
        }
        throw new IllegalArgumentException("Invalid search field.");
    }

    /**
     * A contributor sees only their own records (PHP {@code AdminBaseModel::getData}): filtered on
     * {@code insert_by}, else {@code user_id}, when the entity has that column.
     */
    private ReadQueryBuilder<T> applyContributorFilter(ReadQueryBuilder<T> builder, ListingInfo<T> info) {
        if (userOperations == null || !userOperations.isContributorOnly() || info.dataSourceClass() == null) {
            return builder;
        }
        Long userId = userOperations.getUserId();
        String column = hasField(info.dataSourceClass(), "insertBy") ? "insert_by"
                : hasField(info.dataSourceClass(), "userId") ? "user_id" : null;
        if (column == null) {
            return builder;
        }
        return builder.where(column, org.hashtagcms.core.eloquent.Operator.EQUALS, userId == null ? "-1" : String.valueOf(userId));
    }

    private static boolean hasField(Class<?> type, String name) {
        for (Class<?> c = type; c != null && c != Object.class; c = c.getSuperclass()) {
            try {
                c.getDeclaredField(name);
                return true;
            } catch (NoSuchFieldException ignored) {
                // keep looking up the hierarchy
            }
        }
        return false;
    }

    private ReadQueryBuilder<T> applyDataWhere(ReadQueryBuilder<T> builder, List<DataWhere> wheres) {
        if (wheres == null || wheres.isEmpty()) return builder;
        for (DataWhere dw : wheres) {
            String op = dw.operator();
            String f = dw.field();
            String v = dw.value();
            switch (op) {
                case "=" -> builder.where(f, org.hashtagcms.core.eloquent.Operator.EQUALS, v);
                case "!=" -> builder.where(f, org.hashtagcms.core.eloquent.Operator.NOT_EQUALS, v);
                case ">" -> builder.where(f, org.hashtagcms.core.eloquent.Operator.GREATER_THAN, v);
                case "<" -> builder.where(f, org.hashtagcms.core.eloquent.Operator.LESS_THAN, v);
                case ">=" -> builder.where(f, org.hashtagcms.core.eloquent.Operator.GREATER_THAN_OR_EQUAL, v);
                case "<=" -> builder.where(f, org.hashtagcms.core.eloquent.Operator.LESS_THAN_OR_EQUAL, v);
                case "IS NULL" -> builder.whereNull(f);
                case "IS NOT NULL" -> builder.whereNotNull(f);
                case "LIKE" -> builder.where(f, org.hashtagcms.core.eloquent.Operator.LIKE, v);
                default -> throw new IllegalArgumentException("Unsupported dataWhere operator: " + op);
            }
        }
        return builder;
    }

    private Map<String, Object> createResponse(List<Map<String, Object>> rows, Long count, ListingInfo<T> info, Map<String, String> searchParams, Long page) {
        Map<String, Object> response = new HashMap<>();

        String basePath = info.basePath2();
        String pathForPagination = basePath;

        // If searching, ensure subsequent pages call the /search endpoint and keep the same q param
        if (searchParams != null && !searchParams.isEmpty()) {
            String qJson;
            try {
                qJson = objectMapper.writeValueAsString(searchParams);
                String encodedQ = URLEncoder.encode(qJson, StandardCharsets.UTF_8);
                pathForPagination = basePath + "/search?q=" + encodedQ;
            } catch (Exception ex) {
                // Fallback to /search without q if serialization fails (will reset filter on page change)
                pathForPagination = basePath + "/search";
            }
        }

        Paginator paginator = addPagination(rows, page, count, perPage(), pathForPagination, uiConfig.getPrevSign(), uiConfig.getNextSign());
        response.put(Constants.FieldNames.PAGINATOR, paginator);
        response.put("searchParams", searchParams != null ? searchParams : new HashMap<>());

        addMetadata(response, info);
        return response;
    }

    private void addMetadata(Map<String, Object> data, ListingInfo<T> info) {
        data.put(Constants.FieldNames.DATA_SOURCE,  info.dataSourceClass().getSimpleName());
        data.put(Constants.FieldNames.DATA_WITH,    info.dataWith());

        List<Object> fieldList = parseFields(data, info);
        data.put(Constants.FieldNames.DATA_FIELDS,  fieldList);
        data.put(Constants.FieldNames.SUPPORTED_LANGS, getLangList(org.hashtagcms.core.eloquent.scope.SiteScope.currentSiteId()));

        boolean hasLangs = Arrays.stream(info.dataSourceClass().getDeclaredFields())
                .anyMatch(f -> f.getName().equals("langs"));
        data.put(Constants.FieldNames.HAS_LANG_METHOD, hasLangs);
        data.put(Constants.FieldNames.DATA_WHERE,   info.dataWhere());

        Map<String, Object> extra = new HashMap<>();
        info.extraData().forEach((k, v) -> extra.put(k, v.get()));
        data.put(Constants.FieldNames.EXTRA_DATA, extra);

        data.put("siteLabel",  uiConfig.getSiteLabel());
        data.put(Constants.FieldNames.ACTION_FIELDS,  info.actionFields().toArray(new String[0]));
        data.put(Constants.FieldNames.MIN_RESULTS,    info.minResults());

        List<Object> fieldsName = new ArrayList<>(fieldList);
        if (!info.actionFields().isEmpty() && !fieldList.isEmpty()) {
            fieldsName.add(Map.of("label", "Action", "key", "action"));
        }
        data.put(Constants.FieldNames.FIELDS_NAME,         fieldsName);
        data.put(Constants.FieldNames.MORE_ACTION_FIELDS,  info.moreActionFields());
        data.put(Constants.FieldNames.MORE_ACTION_BAR_ITEMS, info.moreActionBarItems());
        Set<String> rights = userOperations != null ? userOperations.getUserRights() : Collections.emptySet();
        data.put(Constants.FieldNames.USER_RIGHTS,         rights);
        data.put("userRights",                             rights);
        data.put(Constants.FieldNames.ALL_MODULES,         buildModuleHierarchy());
        data.put(Constants.FieldNames.MODULE_ALLOWED,      userOperations != null ? userOperations.getAllowedModules() : Collections.emptyList());
        data.put("moduleName",      info.moduleName());
        data.put("controllerName",  info.moduleName());
        data.put("activeController", info.moduleName());
        data.putIfAbsent("searchParams", new HashMap<>());
        data.putIfAbsent("layout", "table");
        data.put("actionIconCss",   uiConfig.getAdmin().getActionIconCss());
        data.put("makeFieldAsLink", uiConfig.getAdmin().getMakeFieldAsLink());
        data.put("actionAsAjax",    uiConfig.getAdmin().getActionAsAjax());
        data.put("showDeletePopup", uiConfig.isShowDeletePopup());
        data.put("showDownloadButton", uiConfig.isShowDownloadButton());
        data.put("basePath", uiConfig.getContextPath());
        data.put("adminPrefix",     uiConfig.getAdminPrefix());
        data.put("apiPrefix",       uiConfig.getApiPrefix());
        data.put("adminConfig",     uiConfig.getFullAdminConfig());
    }

    public static List<String> extractSelectColumns(List<?> fields) {
        if (fields == null || fields.isEmpty()) return List.of();
        List<String> cols = new ArrayList<>();
        for (Object f : fields) {
            String col = extractColumnKey(f);
            if (col == null || col.isBlank()) {
                continue;
            }
            // "zone.name as Zone": the alias is only the column heading (as in PHP). The listing
            // reads the value by its key (row.zone.name), so the alias must not reach the SELECT,
            // or the related row comes back as {Zone: ...} and the column shows empty.
            col = col.split("(?i)\\s+as\\s+", 2)[0].trim();
            if (!col.isEmpty() && !cols.contains(col)) {
                cols.add(col);
            }
        }
        return cols;
    }

    public static String extractColumnKey(Object field) {
        if (field == null) return null;
        if (field instanceof DataField df) {
            return df.getKey() != null ? df.getKey().trim() : (df.getLabel() != null ? df.getLabel().trim() : null);
        }
        if (field instanceof Map<?, ?> map) {
            Object key = map.get("key");
            if (key == null) {
                key = map.get("label");
            }
            return key != null ? key.toString().trim() : null;
        }
        if (field instanceof String s) {
            return s.trim();
        }
        return field.toString().trim();
    }

    private List<Object> parseFields(Map<String, Object> data, ListingInfo<T> info) {
        if (info.dataFields() == null || info.dataFields().isEmpty()) return List.of();
        if (info.dataFields().size() == 1 && "*".equals(info.dataFields().get(0))) {
            if (data.get(Constants.FieldNames.PAGINATOR) instanceof Paginator p && !p.getData().isEmpty()) {
                return new ArrayList<>(p.getData().get(0).keySet());
            }
            return List.of();
        }

        return info.dataFields().stream().map(f -> {
            if (f instanceof String s) {
                String[] parts = s.split(" as ", 2);
                return parts.length == 2 ? Map.of("label", parts[1].trim(), "key", parts[0].trim()) : s;
            }
            if (f instanceof DataField df) {
                return df.toMap();
            }
            return f;
        }).collect(Collectors.toList());
    }

    /** Languages configured for a site, with the site/lang pivot, for the listing UI. */
    private List<Map<String, Object>> getLangList(final Long siteId) {
        List<SiteLang> siteLangList = siteLangRepository.findAllBySiteId(siteId);
        List<Map<String, Object>> langs = new ArrayList<>();
        for (SiteLang siteLang : siteLangList) {
            Lang lang = siteLang.getLang();
            if (lang == null) {
                continue; // a soft-deleted language is not offered, as in PHP
            }
            Map<String, Object> langData = objectMapper.convertValue(lang, new TypeReference<>() {});
            langData.put(Constants.PIVOT, Map.of(
                    "site_id", siteLang.getSiteLangId().getSiteId(),
                    "lang_id", siteLang.getSiteLangId().getLangId()));
            langs.add(langData);
        }
        return langs;
    }

    private List<CMSModuleDTO> buildModuleHierarchy() {
        List<CMSModuleDTO> flat = cmsModulesRepository.findAllDTOs();
        Map<Long, CMSModuleDTO> map = flat.stream().collect(Collectors.toMap(CMSModuleDTO::getId, m -> m));

        return flat.stream().filter(m -> {
            if (m.getParent_id() != null && map.containsKey(m.getParent_id())) {
                map.get(m.getParent_id()).getChild().add(m);
                return false;
            }
            return true;
        }).toList();
    }

}