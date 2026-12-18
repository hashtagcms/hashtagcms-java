package org.hashtagcms.admin.controller;

import java.util.HashMap;
import java.util.Map;

/**
 * Builds the page row and its language row from a posted page form. Pages and blog posts
 * share one form and one table, so the page and blog controllers save through this.
 */
final class PageSaveSupport {

    /**
     * PHP {@code Category::parentOnlyDynamic()}: the categories a page or blog post can belong to are the active
     * site's categories that have a link rewrite pattern ({@code {link_rewrite}} or {@code {link_rewrite?}}).
     */
    static java.util.List<org.hashtagcms.core.model.Category> dynamicCategories(
            java.util.List<org.hashtagcms.core.model.Category> all, Long siteId) {
        return all.stream()
                .filter(c -> c.getDeletedAt() == null)
                .filter(c -> siteId == null || siteId.equals(c.getSiteId()))
                .filter(c -> c.getLinkRewritePattern() != null && !c.getLinkRewritePattern().isBlank())
                .toList();
    }

    /** The page row and the language row to save. */
    record PageRows(Map<String, Object> page, Map<String, Object> lang) {}

    /** The controller's {@code pick}: posted fields by name, checkbox pairs resolved. */
    @FunctionalInterface
    interface Picker {
        Map<String, Object> pick(Map<String, Object> source, String... keys);
    }

    private PageSaveSupport() {
    }

    /**
     * @param picker      the controller's field picker
     * @param contentType the content type to store ({@code page} or {@code blog}); a page form may
     *                    pass its own when {@code fromForm} is true
     * @param fromForm    whether the form's own {@code content_type} wins over {@code contentType}
     * @param userId      the signed-in user, recorded as the author (and as the editor)
     */
    static PageRows fromRequest(Picker picker, Map<String, Object> request, String contentType, boolean fromForm, Long userId) {
        Map<String, Object> page = picker.pick(request,
                "id", "category_id", "platform_id", "link_rewrite", "content_type",
                "publish_status", "enable_comments", "exclude_in_listing", "menu_placement", "site_id",
                "alias", "required_login", "parent_id", "header_content", "footer_content",
                "link_navigation", "author", "content_source");
        // PHP BlogPageCommon: publish_at / expire_at, an empty field clears the date.
        for (String date : new String[] {"publish_at", "expire_at"}) {
            Map<String, Object> posted = picker.pick(request, date);
            if (posted.containsKey(date)) page.put(date, BaseController.parseDateTime(posted.get(date)));
        }
        Object posted = page.get("content_type");
        if (!fromForm || posted == null || posted.toString().isBlank()) {
            page.put("content_type", contentType);
        }
        if (page.get("alias") == null || page.get("alias").toString().isBlank()) {
            page.put("alias", page.get("link_rewrite"));
        }
        page.putIfAbsent("site_id", org.hashtagcms.core.eloquent.scope.SiteScope.currentSiteId());

        Map<String, Object> postedLang = picker.pick(request,
                "lang_name", "lang_title", "lang_description", "lang_page_content",
                "lang_target", "lang_link_relation", "lang_meta_title", "lang_meta_keywords",
                "lang_meta_description", "lang_meta_robots", "lang_meta_canonical", "lang_active_key");
        Map<String, Object> lang = new HashMap<>();
        for (var entry : postedLang.entrySet()) {
            String key = entry.getKey().startsWith("lang_") ? entry.getKey().substring(5) : entry.getKey();
            lang.put(key, entry.getValue());
        }
        if (lang.get("title") == null || lang.get("title").toString().isBlank()) {
            lang.put("title", lang.get("name"));
        }
        for (String optional : new String[] {"target", "link_relation"}) {
            if (lang.containsKey(optional) && (lang.get(optional) == null || lang.get(optional).toString().isBlank())) {
                lang.put(optional, null);
            }
        }
        lang.putIfAbsent("page_content", "");

        Object id = request.get("id");
        boolean isCreate = id == null || "0".equals(String.valueOf(id)) || String.valueOf(id).isBlank();
        if (isCreate) page.put("insert_by", userId);
        page.put("update_by", userId);
        return new PageRows(page, lang);
    }

    /**
     * PHP {@code BlogPageCommon::saveBlogPageData} media handling, in the same order: a non-"0"
     * {@code img_deleted} / {@code attachment_deleted} empties the column, a typed {@code image_path}
     * sets the image, and an uploaded {@code img} / {@code attachment} file wins over both. A column
     * none of these touch is left as it is. A file type that is not allowed throws
     * {@link IllegalArgumentException} from {@code upload}.
     */
    static void putMedia(Map<String, Object> page, Picker picker, Map<String, Object> request,
                         java.util.function.Function<org.springframework.web.multipart.MultipartFile, String> upload,
                         org.springframework.web.multipart.MultipartFile img,
                         org.springframework.web.multipart.MultipartFile attachment) {
        Map<String, Object> posted = picker.pick(request, "img_deleted", "attachment_deleted", "image_path");
        if (isSet(posted.get("img_deleted"))) page.put("img", "");
        if (isSet(posted.get("attachment_deleted"))) page.put("attachment", "");

        Object imagePath = posted.get("image_path");
        if (imagePath != null && !imagePath.toString().isBlank()) page.put("img", imagePath.toString().trim());

        String uploadedImg = upload.apply(img);
        if (uploadedImg != null) page.put("img", uploadedImg);

        String uploadedAttachment = upload.apply(attachment);
        if (uploadedAttachment != null) page.put("attachment", uploadedAttachment);
    }

    private static boolean isSet(Object flag) {
        return flag != null && !flag.toString().isBlank() && !"0".equals(flag.toString());
    }
}
