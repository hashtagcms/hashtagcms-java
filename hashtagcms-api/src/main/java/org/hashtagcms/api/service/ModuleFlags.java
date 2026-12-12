package org.hashtagcms.api.service;

import org.hashtagcms.api.dto.*;

import java.lang.reflect.Array;
import java.util.*;

/**
 * Page-level results of a module's {@code is_mandatory}, {@code is_seo_module} and
 * {@code required_login} flags, worked out the way PHP's {@code ModuleLoader} and
 * {@code DataLoader::getHtmlMetaData} do:
 * <ul>
 *   <li><b>Mandatory:</b> a module flagged {@code is_mandatory} that returns an empty list
 *       means the page's content was not found; the frontend answers 404.</li>
 *   <li><b>SEO:</b> the first module flagged {@code is_seo_module} that returns data supplies
 *       the page's meta title, description, keywords, robots and canonical URL (each falls
 *       back to the category's own value), extra head/footer HTML, and the page info
 *       ({@code id}, {@code name}, {@code link_rewrite}, {@code active_key}).</li>
 *   <li><b>Login:</b> the page requires login when the category does, or when the SEO
 *       module's first row (the page being shown) has {@code required_login = 1}.</li>
 * </ul>
 */
public final class ModuleFlags {

    /** PHP's default robots value when neither the SEO module nor the category sets one. */
    static final String DEFAULT_ROBOTS = "index, follow";

    private ModuleFlags() {
    }

    /** True unless the module is mandatory and returned an empty list (PHP: {@code is_array($data) && count($data) === 0}). */
    public static boolean isContentFound(ModuleData module) {
        return module == null || module.getIsMandatory() != 1 || !isEmptyList(module.getData());
    }

    /** Modules of the page in render order: hook by hook, each hook's modules by position. */
    static List<ModuleData> modules(ThemeData theme) {
        List<ModuleData> result = new ArrayList<>();
        if (theme == null || theme.getHooks() == null) {
            return result;
        }
        for (HookDataWithModule hook : theme.getHooks()) {
            if (hook != null && hook.getModules() != null) {
                hook.getModules().stream().filter(Objects::nonNull).forEach(result::add);
            }
        }
        return result;
    }

    /** False when any mandatory module came back empty. */
    static boolean contentFound(List<ModuleData> modules) {
        return modules.stream().allMatch(ModuleFlags::isContentFound);
    }

    /**
     * True when the category requires login, or the page's main (SEO) module's first row has
     * {@code required_login = 1}. Other modules do not count: a "latest posts" list on a public
     * page may hold a members-only post, and that must not lock the page (PHP 3.1.2).
     */
    static boolean loginRequired(CategoryData category, List<ModuleData> modules) {
        if (category != null && category.getRequiredLogin() == 1) {
            return true;
        }
        Map<String, Object> page = seoRow(modules);
        return page != null && isOne(value(page, "required_login"));
    }

    /** The first row of the first SEO module that returned data, or null. */
    static Map<String, Object> seoRow(List<ModuleData> modules) {
        for (ModuleData module : modules) {
            if (module.getIsSeoModule() == 1) {
                Map<String, Object> row = firstRow(module.getData());
                if (row != null && !row.isEmpty()) {
                    return row;
                }
            }
        }
        return null;
    }

    /** Page info from the SEO row (PHP {@code meta.page}); id -1 and blanks when there is none. */
    static PageInfo pageInfo(Map<String, Object> seo) {
        if (seo == null) {
            return PageInfo.builder().id(-1L).linkRewrite("").activeKey("").name("").build();
        }
        Object id = value(seo, "id");
        Long pageId = null;
        if (id instanceof Number n) {
            pageId = n.longValue();
        } else if (id != null && !id.toString().isBlank()) {
            try {
                pageId = Long.valueOf(id.toString().trim());
            } catch (NumberFormatException ignored) {
                // leave null: not a numeric id
            }
        }
        return PageInfo.builder()
                .id(pageId)
                .linkRewrite(text(seo, "link_rewrite", ""))
                .activeKey(text(seo, "active_key", ""))
                .name(text(seo, "name", ""))
                .build();
    }

    /**
     * Leaves out what PHP's {@code ModuleResource} leaves out: the module's query ({@code queryStatement},
     * {@code queryAs}) outside a local or dev environment, and its data source ({@code dataHandler},
     * {@code dataKeyMap}, {@code methodType}, {@code serviceParams}) unless the environment is local or dev or the
     * module is a {@code ServiceLater} one, which the client loads from that URL itself.
     */
    static ModuleData exposeAsPhp(ModuleData module, boolean localEnvironment) {
        if (module == null || localEnvironment) return module;
        module.setQueryStatement(null);
        module.setQueryAs(null);
        if (!"servicelater".equalsIgnoreCase(module.getDataType())) {
            module.setDataHandler(null);
            module.setDataKeyMap(null);
            module.setMethodType(null);
            module.setServiceParams(null);
        }
        return module;
    }

    /** PHP DataLoader's generator tag, which starts the page's head HTML. */
    static final String GENERATOR = "<meta name=\"generator\" content=\"HashtagCMS (https://www.hashtagcms.org/)\">";

    /**
     * The page's {@code html}, built as PHP's {@code DataLoader::getHtmlMetaData} builds it.
     *
     * <ul>
     *   <li>{@code head.headerContent}: the generator tag, the theme's head HTML, the category's, then the SEO
     *       module's, as one item;</li>
     *   <li>{@code head.meta}: SEO module values first, then the category's, then the site title; all five keys,
     *       nulls included;</li>
     *   <li>{@code head.links}: the favicon;</li>
     *   <li>{@code body.content.skeleton}: the theme's skeleton;</li>
     *   <li>{@code body.footer.footerContent}: the theme's footer HTML, the category's, then the SEO module's.</li>
     * </ul>
     *
     * <p>The theme's asset placeholders are filled with {@code themeBase} in all of it, as PHP's
     * {@code parseStringForPath} does; the caller fills {@code meta.theme} the same way.</p>
     *
     * @param themeBase the theme's asset folder, for example {@code /assets/fe/modern}
     * @param version   the frontend asset version, or blank
     * @param favicon   the favicon's URL
     */
    static Html html(CategoryData category, SiteData site, Map<String, Object> seo, ThemeData theme,
                     String themeBase, String version, String favicon) {
        String categoryTitle = category == null ? null
                : (isBlank(category.getMetaTitle()) ? category.getTitle() : category.getMetaTitle());
        String categoryRobots = category == null || isBlank(category.getMetaRobots()) ? DEFAULT_ROBOTS : category.getMetaRobots();

        String title = pick(seo, "meta_title", categoryTitle);
        if (isBlank(title) && site != null) {
            title = site.getTitle();
        }
        CategoryMeta meta = CategoryMeta.builder()
                .metaTitle(title)
                .metaDescription(pick(seo, "meta_description", category == null ? null : category.getMetaDescription()))
                .metaKeywords(pick(seo, "meta_keywords", category == null ? null : category.getMetaKeywords()))
                .metaRobots(pick(seo, "meta_robots", categoryRobots))
                .metaCanonical(pick(seo, "meta_canonical", category == null ? null : category.getMetaCanonical()))
                .build();

        String head = GENERATOR
                + nullToEmpty(theme == null ? null : theme.getHeaderContent())
                + nullToEmpty(category == null ? null : category.getHeaderContent())
                + nullToEmpty(seo == null ? null : text(seo, "header_content", null));
        String footer = nullToEmpty(theme == null ? null : theme.getFooterContent())
                + nullToEmpty(category == null ? null : category.getFooterContent())
                + nullToEmpty(seo == null ? null : text(seo, "footer_content", null));
        String skeleton = theme == null ? null : theme.getSkeleton();

        Head headTag = Head.builder()
                .title(title)
                .meta(meta)
                .headerContent(List.of(HtmlContent.builder().order(1)
                        .html(org.hashtagcms.support.util.AssetPaths.fill(head, themeBase, version)).build()))
                .links(List.of(Links.builder().rel("shortcut icon").href(favicon).build()))
                .build();
        Body body = Body.builder()
                .bodyContent(BodyContent.builder()
                        .skeleton(org.hashtagcms.support.util.AssetPaths.fill(skeleton, themeBase, version)).build())
                .bodyFooter(BodyFooter.builder().footerContent(List.of(HtmlContent.builder().order(1)
                        .html(org.hashtagcms.support.util.AssetPaths.fill(footer, themeBase, version)).build())).build())
                .build();
        return Html.builder().head(headTag).body(body).build();
    }

    private static String nullToEmpty(String s) {
        return s == null ? "" : s;
    }

    // Helpers ---------------------------------------------------------------------------

    private static boolean isEmptyList(Object data) {
        if (data instanceof Collection<?> c) {
            return c.isEmpty();
        }
        if (data instanceof Map<?, ?> m) {
            return m.isEmpty();
        }
        return data != null && data.getClass().isArray() && Array.getLength(data) == 0;
    }

    /** PHP: {@code $data[0]} when it is an array, else the data itself when it is a map. */
    @SuppressWarnings("unchecked")
    static Map<String, Object> firstRow(Object data) {
        Object first = data;
        if (data instanceof List<?> list) {
            first = list.isEmpty() ? null : list.getFirst();
        } else if (data != null && data.getClass().isArray()) {
            first = Array.getLength(data) == 0 ? null : Array.get(data, 0);
        }
        return first instanceof Map<?, ?> map ? (Map<String, Object>) map : null;
    }

    /** Looks a key up as written ({@code meta_title}) or in camelCase ({@code metaTitle}). */
    private static Object value(Map<String, Object> row, String snakeKey) {
        if (row.containsKey(snakeKey)) {
            return row.get(snakeKey);
        }
        StringBuilder camel = new StringBuilder();
        boolean upper = false;
        for (char c : snakeKey.toCharArray()) {
            if (c == '_') {
                upper = true;
            } else {
                camel.append(upper ? Character.toUpperCase(c) : c);
                upper = false;
            }
        }
        return row.get(camel.toString());
    }

    private static String text(Map<String, Object> row, String key, String fallback) {
        Object v = value(row, key);
        return v == null || v.toString().isBlank() ? fallback : v.toString();
    }

    /** The SEO row's value when present and not empty (PHP {@code !empty()}), else the fallback. */
    private static String pick(Map<String, Object> seo, String key, String fallback) {
        return seo == null ? fallback : text(seo, key, fallback);
    }

    private static boolean isOne(Object v) {
        if (v instanceof Number n) {
            return n.intValue() == 1;
        }
        if (v instanceof Boolean b) {
            return b;
        }
        return v != null && "1".equals(v.toString().trim());
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}
