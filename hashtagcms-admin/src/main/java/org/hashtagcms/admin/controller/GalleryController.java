package org.hashtagcms.admin.controller;

import org.hashtagcms.admin.util.AdminMessages;
import org.hashtagcms.admin.cmsmodel.GalleryWrapper;
import org.hashtagcms.admin.util.HashtagCmsValidator;
import org.hashtagcms.common.web.HashtagAdminController;
import org.hashtagcms.admin.service.ViewRenderer;
import org.hashtagcms.core.model.Gallery;
import org.hashtagcms.core.repo.jparepos.GalleryRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.Map;

/**
 * Default {@code /gallery} admin controller.
 * Registered as an overridable default bean in {@code AdminAutoConfiguration}.
 */
@lombok.extern.slf4j.Slf4j
@HashtagAdminController
@RequestMapping("/gallery")
public class GalleryController extends BaseController<Gallery, Long> {



    @Autowired private GalleryRepository galleryRepository;
    @Autowired private HashtagCmsValidator validator;

    public GalleryController(GalleryWrapper galleryWrapper) {
        super(galleryWrapper);
    }

    @Autowired private org.springframework.jdbc.core.JdbcTemplate jdbcTemplate;

    @Autowired(required = false) private org.hashtagcms.core.cache.SiteConfigCacheEvictor siteConfigCacheEvictor;
    @Autowired(required = false) private org.hashtagcms.admin.service.SiteAccessGuard siteAccessGuard;

    private Long activeSiteId() {
        return viewRenderer != null ? viewRenderer.getActiveAdminSiteId() : 1L;
    }

    /** A site id from the request when this user manages it, else null (PHP {@code siteAccessDenied}). */
    private boolean managesSite(Object siteId) {
        return siteAccessGuard == null || (siteId != null && siteAccessGuard.canAccessSite(siteId));
    }

    @Override
    protected void configure() {
        dataFields(
                "id",
                Map.of("label", "image", "key", "path", "isImage", true, "width", "50"),
                "media_type",
                "group_name",
                Map.of("label", "Tags", "key", "tag.name", "showAllScopes", true),
                "media_key"
        );
        dataWith("tag");
        actionFields("edit", "delete");

        bindData("typeGroups", () -> galleryRepository.findDistinctMediaType());
        bindData("imageGroups", () -> galleryRepository.findDistinctGroupName());
        moreActionBarItems(java.util.List.of(
                java.util.Map.of(
                        "label", "Sort Modules",
                        "as", "icon",
                        "icon_css", "fa fa-sort",
                        "action", "gallery/sort"
                )
        ));
    }

    @org.springframework.web.bind.annotation.GetMapping(value = {"/sort", "/sort/{typeGroups}/{groups}"})
    public String sort(@org.springframework.web.bind.annotation.PathVariable(required = false) String typeGroups,
                       @org.springframework.web.bind.annotation.PathVariable(required = false) String groups,
                       Model model) {
        java.util.List<String> types = galleryRepository.findDistinctMediaType();
        java.util.List<String> imageGroups = galleryRepository.findDistinctGroupName();

        String selectedType = typeGroups;
        String selectedGroup = groups;
        java.util.List<Gallery> galleries = java.util.List.of();

        if (selectedType != null && selectedGroup != null && !selectedType.isBlank() && !selectedGroup.isBlank()) {
            galleries = galleryRepository.findByMediaTypeAndGroupNameAndDeletedAtIsNullOrderByPositionAsc(selectedType, selectedGroup);
        } else if (!types.isEmpty() && !imageGroups.isEmpty()) {
            selectedType = types.get(0);
            selectedGroup = imageGroups.get(0);
            galleries = galleryRepository.findByMediaTypeAndGroupNameAndDeletedAtIsNullOrderByPositionAsc(selectedType, selectedGroup);
        }

        // PHP Gallery has a site scope: only the admin's current site's media.
        Long site = activeSiteId();
        galleries = galleries.stream().filter(g -> site == null || site.equals(g.getSiteId())).toList();

        Map<String, Object> viewData = new java.util.HashMap<>();
        viewData.put("backURL", basePath2);
        viewData.put("typeGroups", types);
        viewData.put("imageGroups", imageGroups);
        viewData.put("mediaType", selectedType);
        viewData.put("groupName", selectedGroup);
        viewData.put("data", galleries);
        // PHP: ['id' => 'id', 'label' => 'path', 'isImage' => true]
        viewData.put("fields", Map.of("id", "id", "label", "path", "isImage", true));
        viewData.put("moduleName", "Gallery");
        viewData.put("controllerName", "gallery");
        return viewRenderer.render(viewRenderer.view("gallery/sorting"), viewData, model);
    }

    /**
     * PHP-parity: {@code GalleryController::updateIndex}. Accepts {@code {"data": [...]}} or a
     * top-level array of {@code {id, position}} (or {@code {where: {id}, position}}) rows,
     * updates {@code galleries.position} and clears the site config cache.
     */
    @PostMapping("/updateIndex")
    @org.springframework.web.bind.annotation.ResponseBody
    public org.springframework.http.ResponseEntity<?> updateIndex(@org.springframework.web.bind.annotation.RequestBody Object payload) {
        Object rawData = (payload instanceof Map<?, ?> map && map.containsKey("data")) ? map.get("data") : payload;
        if (!(rawData instanceof java.util.List<?> list)) {
            return org.springframework.http.ResponseEntity.ok(Map.of("isSaved", 0, "indexUpdated", 0, "error", "Invalid data format"));
        }
        int count = 0;
        try {
            for (Object item : list) {
                if (!(item instanceof Map<?, ?> m)) continue;
                Object idObj = m.get("id");
                if (idObj == null && m.get("where") instanceof Map<?, ?> where) idObj = where.get("id");
                if (idObj == null) continue;
                Object posObj = m.get("position");
                long id = Long.parseLong(idObj.toString());
                int pos = posObj != null ? Integer.parseInt(posObj.toString()) : 0;
                // Only rows of the admin's current site; ids of another site are ignored.
                count += jdbcTemplate.update("UPDATE galleries SET position = ? WHERE id = ? AND site_id = ?", pos, id, activeSiteId());
            }
            if (siteConfigCacheEvictor != null) {
                siteConfigCacheEvictor.clearConfigCache(activeSiteId());
            }
        } catch (Exception e) {
            return org.springframework.http.ResponseEntity.ok(Map.of("isSaved", false, "error", true,
                    "message", String.valueOf(e.getMessage())));
        }
        fireSorted(rawData);
        return org.springframework.http.ResponseEntity.ok(Map.of("isSaved", true, "indexUpdated", count, "affected", count));
    }

    /**
     * PHP-parity: {@code GalleryController::getGalleryGroup} — distinct gallery groups
     * for the active site matching the term (hc-auto-suggest, display-field="group_name").
     */
    @org.springframework.web.bind.annotation.GetMapping("/getGalleryGroup")
    @org.springframework.web.bind.annotation.ResponseBody
    public java.util.List<Map<String, Object>> getGalleryGroup(@RequestParam(value = "q", required = false) String q,
                                                               @RequestParam(value = "site_id", required = false) Long siteId) {
        Long site = (siteId != null) ? siteId : activeSiteId();
        if (!managesSite(site)) return java.util.List.of();
        String term = "%" + (q == null ? "" : q) + "%";
        return jdbcTemplate.query(
                "SELECT DISTINCT group_name FROM galleries WHERE site_id = ? " +
                "AND group_name IS NOT NULL AND group_name != '' AND group_name LIKE ? AND deleted_at IS NULL ORDER BY group_name",
                (rs, rowNum) -> Map.of("group_name", rs.getString(1)), site, term);
    }

    /**
     * PHP-parity: {@code GalleryController::getGalleryType} — distinct media types for
     * the active site matching the term (hc-auto-suggest, display-field="media_type").
     */
    @org.springframework.web.bind.annotation.GetMapping("/getGalleryType")
    @org.springframework.web.bind.annotation.ResponseBody
    public java.util.List<Map<String, Object>> getGalleryType(@RequestParam(value = "q", required = false) String q,
                                                              @RequestParam(value = "site_id", required = false) Long siteId) {
        Long site = (siteId != null) ? siteId : activeSiteId();
        if (!managesSite(site)) return java.util.List.of();
        String term = "%" + (q == null ? "" : q) + "%";
        return jdbcTemplate.query(
                "SELECT DISTINCT media_type FROM galleries WHERE site_id = ? " +
                "AND media_type IS NOT NULL AND media_type != '' AND media_type LIKE ? AND deleted_at IS NULL ORDER BY media_type",
                (rs, rowNum) -> Map.of("media_type", rs.getString(1)), site, term);
    }

    /**
     * PHP-parity: {@code GalleryController::getAllImages} — all image rows (newest first)
     * for the media picker/browser.
     */
    @org.springframework.web.bind.annotation.GetMapping("/getAllImages")
    @org.springframework.web.bind.annotation.ResponseBody
    public java.util.List<Map<String, Object>> getAllImages() {
        return jdbcTemplate.queryForList(
                "SELECT * FROM galleries WHERE media_type = 'image' AND deleted_at IS NULL AND site_id = ? ORDER BY id DESC",
                activeSiteId());
    }

    /**
     * PHP-parity: {@code GalleryController::searchImages} — images tagged with a name
     * matching {@code tag}, for the media browser's search box.
     */
    @org.springframework.web.bind.annotation.GetMapping("/searchImages/{tag}")
    @org.springframework.web.bind.annotation.ResponseBody
    public java.util.List<Map<String, Object>> searchImages(@org.springframework.web.bind.annotation.PathVariable("tag") String tag) {
        return jdbcTemplate.queryForList(
                "SELECT g.* FROM galleries g " +
                "JOIN gallery_tag gt ON gt.gallery_id = g.id " +
                "JOIN tags t ON t.id = gt.tag_id " +
                "WHERE g.deleted_at IS NULL AND g.site_id = ? AND t.name LIKE ? GROUP BY g.id ORDER BY g.id DESC",
                activeSiteId(), "%" + (tag == null ? "" : tag) + "%");
    }

    /**
     * PHP-parity: {@code GalleryController::uploadFiles} — bulk-upload images (with a
     * shared group/media-type and comma-separated tags), returning the created rows so
     * the media browser can prepend them. Response: {@code {status, message, data:[rows]}}.
     */
    @Override
    @org.springframework.web.bind.annotation.GetMapping(value = {"/create", "/add", "/edit/{id}"})
    public String form(@org.springframework.web.bind.annotation.PathVariable(required = false) Long id, Model model) {
        String view = super.form(id, model);
        if (id != null && id > 0) {
            java.util.List<String> tagNames = jdbcTemplate.query(
                    "SELECT t.name FROM tags t JOIN gallery_tag gt ON gt.tag_id = t.id WHERE gt.gallery_id = ?",
                    (rs, rowNum) -> rs.getString(1), id);
            if (!tagNames.isEmpty()) {
                model.addAttribute("tags", String.join(", ", tagNames));
            }
        }
        return view;
    }

    /**
     * PHP-parity: {@code GalleryController::uploadFiles} — bulk-upload images (with a
     * shared group/media-type and comma-separated tags), returning the created rows so
     * the media browser can prepend them. Response: {@code {status, message, data:[rows]}}.
     */
    @PostMapping("/uploadFiles")
    @org.springframework.web.bind.annotation.ResponseBody
    public org.springframework.http.ResponseEntity<?> uploadFiles(
            @RequestParam(value = "images[]", required = false) org.springframework.web.multipart.MultipartFile[] imagesArray,
            @RequestParam(value = "images", required = false) org.springframework.web.multipart.MultipartFile[] images,
            @RequestParam(value = "groupName", required = false) String groupName,
            @RequestParam(value = "mediaType", required = false) String mediaType,
            @RequestParam(value = "tags", required = false) String tags) {
        org.springframework.web.multipart.MultipartFile[] fileList =
                (imagesArray != null && imagesArray.length > 0) ? imagesArray : images;
        return uploadFiles(fileList, groupName, mediaType, tags);
    }

    public org.springframework.http.ResponseEntity<?> uploadFiles(
            org.springframework.web.multipart.MultipartFile[] images,
            String groupName,
            String mediaType,
            String tags) {
        if (images == null || images.length == 0) {
            return org.springframework.http.ResponseEntity.badRequest().body(Map.of("status", false, "message", "No files uploaded"));
        }
        Long siteId = (viewRenderer != null) ? viewRenderer.getActiveAdminSiteId() : 1L;
        Long userId = (viewRenderer != null && viewRenderer.getUser() != null) ? viewRenderer.getUser().getId() : 1L;
        String group = (groupName == null || groupName.isBlank()) ? null : groupName.toLowerCase();
        String type = (mediaType == null || mediaType.isBlank()) ? "image" : mediaType.toLowerCase();
        java.util.List<Long> ids = new java.util.ArrayList<>();
        try {
            for (org.springframework.web.multipart.MultipartFile file : images) {
                if (file == null || file.isEmpty()) continue;
                String path = upload("gallery", file);
                if (path == null) continue;
                Map<String, Object> saveData = new java.util.HashMap<>();
                saveData.put("site_id", siteId);
                saveData.put("path", path);
                saveData.put("media_type", type);
                saveData.put("group_name", group);
                saveData.put("insert_by", userId);
                saveData.put("update_by", userId);
                saveData(saveData);
                Long newId = jdbcTemplate.queryForObject(
                        "SELECT id FROM galleries WHERE site_id = ? AND path = ? ORDER BY id DESC LIMIT 1", Long.class, siteId, path);
                if (newId != null) {
                    ids.add(newId);
                    if (tags != null && !tags.isBlank()) saveTags(newId, tags.split(","));
                }
            }
        } catch (Exception e) {
            log.error("Error uploading gallery files: {}", e.getMessage(), e);
            return org.springframework.http.ResponseEntity.badRequest().body(Map.of("status", false, "message", e.getMessage()));
        }
        java.util.List<Map<String, Object>> created = ids.isEmpty() ? java.util.List.of()
                : jdbcTemplate.queryForList(
                        "SELECT * FROM galleries WHERE id IN (" +
                        ids.stream().map(x -> "?").collect(java.util.stream.Collectors.joining(",")) + ") ORDER BY id DESC",
                        ids.toArray());
        return org.springframework.http.ResponseEntity.ok(Map.of(
                "status", true, "message", "Images uploaded successfully", "data", created));
    }

    /**
     * Port of PHP {@code Gallery::saveTags} — upsert each tag and attach it to the
     * gallery row (replacing any existing links for that row).
     */
    private void saveTags(Long galleryId, String[] tags) {
        jdbcTemplate.update("DELETE FROM gallery_tag WHERE gallery_id = ?", galleryId);
        for (String raw : tags) {
            String tag = raw == null ? "" : raw.trim().toLowerCase();
            if (tag.isEmpty()) continue;
            Long tagId = jdbcTemplate.query("SELECT id FROM tags WHERE name = ? LIMIT 1",
                    rs -> rs.next() ? rs.getLong(1) : null, tag);
            if (tagId == null) {
                jdbcTemplate.update("INSERT INTO tags (name, created_at) VALUES (?, NOW())", tag);
                tagId = jdbcTemplate.queryForObject("SELECT id FROM tags WHERE name = ? LIMIT 1", Long.class, tag);
            }
            jdbcTemplate.update("INSERT INTO gallery_tag (gallery_id, tag_id) VALUES (?, ?)", galleryId, tagId);
        }
    }

    @PostMapping("/save")
    public String store(jakarta.servlet.http.HttpServletRequest httpRequest,
                        @RequestParam Map<String, Object> request,
                        @RequestParam(value = "image", required = false) org.springframework.web.multipart.MultipartFile imageFile,
                        Model model) {
        var validation = validator.validate(request, Map.of(
                "media_type", "required|max:50",
                "site_id", "required"
        ));
        if (validation.fails()) return validationError(validation, request, model);

        // Collect all uploaded files from multipart request (supporting "image", "image[]", or any uploaded file)
        java.util.List<org.springframework.web.multipart.MultipartFile> files = new java.util.ArrayList<>();
        if (httpRequest instanceof org.springframework.web.multipart.MultipartHttpServletRequest multipartRequest) {
            java.util.List<org.springframework.web.multipart.MultipartFile> list1 = multipartRequest.getFiles("image");
            if (list1 != null) {
                for (org.springframework.web.multipart.MultipartFile f : list1) {
                    if (f != null && !f.isEmpty()) files.add(f);
                }
            }
            java.util.List<org.springframework.web.multipart.MultipartFile> list2 = multipartRequest.getFiles("image[]");
            if (list2 != null) {
                for (org.springframework.web.multipart.MultipartFile f : list2) {
                    if (f != null && !f.isEmpty()) files.add(f);
                }
            }
            if (files.isEmpty()) {
                for (java.util.List<org.springframework.web.multipart.MultipartFile> flist : multipartRequest.getMultiFileMap().values()) {
                    for (org.springframework.web.multipart.MultipartFile f : flist) {
                        if (f != null && !f.isEmpty()) files.add(f);
                    }
                }
            }
        } else if (imageFile != null && !imageFile.isEmpty()) {
            files.add(imageFile);
        }

        Long id = null;
        Object rawId = request.get("id");
        if (rawId != null && !rawId.toString().isBlank()) {
            try {
                id = Long.parseLong(rawId.toString().trim());
            } catch (NumberFormatException ignored) {}
        }
        boolean isEdit = (id != null && id > 0);

        Long siteId = null;
        Object rawSiteId = request.get("site_id");
        if (rawSiteId != null && !rawSiteId.toString().isBlank()) {
            try {
                siteId = Long.parseLong(rawSiteId.toString().trim());
            } catch (NumberFormatException ignored) {}
        }
        if (siteId == null) {
            siteId = activeSiteId();
        }
        if (!managesSite(siteId)) {
            return renderSaveInfo(request, model, "You do not have access to this site.");
        }

        String mediaType = request.get("media_type") != null ? request.get("media_type").toString().trim().toLowerCase() : "image";
        if (mediaType.isBlank()) mediaType = "image";

        String groupName = request.get("group_name") != null && !request.get("group_name").toString().isBlank()
                ? request.get("group_name").toString().trim().toLowerCase() : null;

        String mediaKey = request.get("media_key") != null && !request.get("media_key").toString().isBlank()
                ? request.get("media_key").toString().trim() : null;

        String tags = request.get("tags") != null && !request.get("tags").toString().isBlank()
                ? request.get("tags").toString().trim() : null;

        if (isEdit) {
            Gallery gallery = galleryRepository.findById(id).orElse(null);
            if (gallery == null) {
                return renderSaveInfo(request, model, "Gallery item not found with ID: " + id);
            }
            if (!managesSite(gallery.getSiteId())) {
                return renderSaveInfo(request, model, "You do not have access to this site.");
            }
            if (!files.isEmpty()) {
                String path = upload("gallery", files.get(0));
                if (path != null) {
                    gallery.setPath(path);
                }
            } else if (request.containsKey("path") && request.get("path") != null && !request.get("path").toString().isBlank()) {
                gallery.setPath(request.get("path").toString().trim());
            }
            gallery.setSiteId(siteId);
            gallery.setMediaType(mediaType);
            gallery.setGroupName(groupName);
            gallery.setMediaKey(mediaKey);
            gallery.setUpdatedAt(new java.util.Date());
            galleryRepository.save(gallery);
            if (tags != null) {
                saveTags(gallery.getId(), tags.split(","));
            }
            return renderSaveInfo(request, model, null);
        } else {
            // Add mode
            boolean hasExplicitPath = request.containsKey("path") && request.get("path") != null && !request.get("path").toString().isBlank();
            if (files.isEmpty() && !hasExplicitPath) {
                return formWithErrors(request, model, Map.of("image", AdminMessages.get("admin.choose_file")));
            }

            if (!files.isEmpty()) {
                for (org.springframework.web.multipart.MultipartFile file : files) {
                    String path = upload("gallery", file);
                    if (path == null) continue;
                    Gallery gallery = Gallery.builder()
                            .siteId(siteId)
                            .path(path)
                            .mediaType(mediaType)
                            .groupName(groupName)
                            .mediaKey(mediaKey)
                            .position(0)
                            .build();
                    gallery.setCreatedAt(new java.util.Date());
                    gallery.setUpdatedAt(new java.util.Date());
                    gallery = galleryRepository.save(gallery);
                    if (tags != null) {
                        saveTags(gallery.getId(), tags.split(","));
                    }
                }
            } else {
                Gallery gallery = Gallery.builder()
                        .siteId(siteId)
                        .path(request.get("path").toString().trim())
                        .mediaType(mediaType)
                        .groupName(groupName)
                        .mediaKey(mediaKey)
                        .position(0)
                        .build();
                gallery.setCreatedAt(new java.util.Date());
                gallery.setUpdatedAt(new java.util.Date());
                gallery = galleryRepository.save(gallery);
                if (tags != null) {
                    saveTags(gallery.getId(), tags.split(","));
                }
            }
            return renderSaveInfo(request, model, null);
        }
    }
}
