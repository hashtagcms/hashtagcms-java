package org.hashtagcms.core.repo.jparepos;

import org.hashtagcms.support.CacheConstant;
import org.hashtagcms.core.model.Category;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Map;

@Repository
public interface CategoryRepository extends JpaRepository<Category, Long> {

    @Cacheable(cacheNames = CacheConstant.JPA_REPOSITORY_CACHE, keyGenerator = CacheConstant.HASH_CODE_KEY_GENERATOR,  unless = "#result == null")
    @Query(value = "select c.id, c.link_rewrite as linkRewrite, c.link_navigation as linkNavigation, c.publish_status as publishStatus, cs.header_content as headerContent, "
            + "cs.footer_content as footerContent, c.controller_name as controllerName,c.has_some_special_module as hasSomeSpecialModule,"
            + "c.has_wap as hasWap,c.insert_by as insertBy, c.is_new as isNew, c.is_root_category as isRootCategory, c.is_site_default as isSiteDefault, "
            + "c.link_rewrite_pattern as linkRewritePattern, "
            + "c.parent_id as parentId, c.read_count as readCount, c.required_login as requiredLogin, c.site_id as siteId,"
            + "c.special_module_alias as specialModuleAlias, c.wap_url as wapUrl, cs.platform_id as platformId, cs.cache_category as cacheCategory, "
            + "cs.exclude_in_listing as excludeInListing, " + "cs.icon, cs.icon_css as iconCss, cs.theme_id as themeId,"
            + "cl.name,cl.title, cl.excerpt as excerpt, cl.content as content, cl.meta_canonical as metaCanonical, cl.meta_description as metaDescription, cl.meta_keywords as metaKeywords,cl.meta_robots as metaRobots, "
            + "cl.meta_title as metaTitle ,cl.third_party_mapping_key as thirdPartyMappingKey, cl.b2b_mapping as b2bMapping, "
            + "cl.active_key as activeKey, cl.is_external as isExternal, cl.link_relation as linkRelation, cs.position as position, c.update_by as updateBy "
            + "from categories c inner join category_langs cl on c.id=cl.category_id "
            + "inner join category_site cs on c.id=cs.category_id where cs.site_id=:siteId and cl.lang_id=:langId and c.link_rewrite=:linkRewrite and c.deleted_at is null and "
            + "cs.platform_id=:platformId", nativeQuery = true)
    Map<String, Object> findCategoryDataCached(@Param("siteId") Long siteId, @Param("langId") Long langId,
                                         @Param("linkRewrite") String linkRewrite,
                                         @Param("platformId") Long platformId);


    @Query(value = "select c.id, c.link_rewrite as linkRewrite, c.link_navigation as linkNavigation, c.publish_status as publishStatus, cs.header_content as headerContent, "
            + "cs.footer_content as footerContent, c.controller_name as controllerName,c.has_some_special_module as hasSomeSpecialModule,"
            + "c.has_wap as hasWap,c.insert_by as insertBy, c.is_new as isNew, c.is_root_category as isRootCategory, c.is_site_default as isSiteDefault, "
            + "c.link_rewrite_pattern as linkRewritePattern, "
            + "c.parent_id as parentId, c.read_count as readCount, c.required_login as requiredLogin, c.site_id as siteId,"
            + "c.special_module_alias as specialModuleAlias, c.wap_url as wapUrl, cs.platform_id as platformId, cs.cache_category as cacheCategory, "
            + "cs.exclude_in_listing as excludeInListing, " + "cs.icon, cs.icon_css as iconCss, cs.theme_id as themeId,"
            + "cl.name,cl.title, cl.excerpt as excerpt, cl.content as content, cl.meta_canonical as metaCanonical, cl.meta_description as metaDescription, cl.meta_keywords as metaKeywords,cl.meta_robots as metaRobots, "
            + "cl.meta_title as metaTitle ,cl.third_party_mapping_key as thirdPartyMappingKey, cl.b2b_mapping as b2bMapping, "
            + "cl.active_key as activeKey, cl.is_external as isExternal, cl.link_relation as linkRelation, cs.position as position, c.update_by as updateBy "
            + "from categories c inner join category_langs cl on c.id=cl.category_id "
            + "inner join category_site cs on c.id=cs.category_id where cs.site_id=:siteId and cl.lang_id=:langId and c.link_rewrite=:linkRewrite and c.deleted_at is null and "
            + "cs.platform_id=:platformId", nativeQuery = true)
    Map<String, Object> findCategoryData(@Param("siteId") Long siteId, @Param("langId") Long langId,
                                         @Param("linkRewrite") String linkRewrite,
                                         @Param("platformId") Long platformId);

    @Cacheable(cacheNames = CacheConstant.JPA_REPOSITORY_CACHE, keyGenerator = CacheConstant.HASH_CODE_KEY_GENERATOR,  unless = "#result == null")
    @Query(value = "select c.id as id,c.controller_name as controllerName,"
            + " c.has_some_special_module as hasSomeSpecialModule,c.has_wap as hasWap,c.insert_by as insertBy,c.is_new as isNew ,"
            + " c.is_root_category as isRootCategory,c.is_site_default as isSiteDefault,c.link_navigation as linkNavigation,"
            + " c.link_rewrite as linkRewrite,c.link_rewrite_pattern as linkRewritePattern,c.parent_id as parentId,"
            + " c.publish_status as publishStatus,c.read_count as readCount,c.required_login as requiredLogin,c.site_id as siteId,"
            + " c.special_module_alias as specialModuleAlias,c.wap_url as wapUrl,cl.excerpt,cl.title,cl.name,cl.lang_id as langId,"
            + " cl.third_party_mapping_key as thirdPartyMappingKey, cl.b2b_mapping as b2bMapping,"
            + " cl.content as content, cl.active_key as activeKey, cl.is_external as isExternal, cl.link_relation as linkRelation,"
            + " cs.position as position, c.update_by as updateBy from categories c inner "
            + " join category_langs cl on c.id=cl.category_id"
            + " inner join category_site cs on c.id=cs.category_id where c.site_id = :siteId"
            + " and cl.lang_id = :langId and cs.platform_id=:platformId and c.deleted_at is null and c.publish_status>0 ", nativeQuery = true)
    List<Map<String, Object>> findCategoryAllDataBySiteIdLangIdAndPlatformIdCached(@Param("siteId") Long siteId, @Param("langId") Long langId,
                                                                             @Param("platformId") Long platformId);

    @Query(value = "select c.id as id,c.controller_name as controllerName,"
            + " c.has_some_special_module as hasSomeSpecialModule,c.has_wap as hasWap,c.insert_by as insertBy,c.is_new as isNew ,"
            + " c.is_root_category as isRootCategory,c.is_site_default as isSiteDefault,c.link_navigation as linkNavigation,"
            + " c.link_rewrite as linkRewrite,c.link_rewrite_pattern as linkRewritePattern,c.parent_id as parentId,"
            + " c.publish_status as publishStatus,c.read_count as readCount,c.required_login as requiredLogin,c.site_id as siteId,"
            + " c.special_module_alias as specialModuleAlias,c.wap_url as wapUrl,cl.excerpt,cl.title,cl.name,cl.lang_id as langId,"
            + " cl.third_party_mapping_key as thirdPartyMappingKey, cl.b2b_mapping as b2bMapping,"
            + " cl.content as content, cl.active_key as activeKey, cl.is_external as isExternal, cl.link_relation as linkRelation,"
            + " cs.position as position, c.update_by as updateBy from categories c inner "
            + " join category_langs cl on c.id=cl.category_id"
            + " inner join category_site cs on c.id=cs.category_id where c.site_id = :siteId"
            + " and cl.lang_id = :langId and cs.platform_id=:platformId and c.deleted_at is null and c.publish_status>0 ", nativeQuery = true)
    List<Map<String, Object>> findCategoryAllDataBySiteIdLangIdAndPlatformId(@Param("siteId") Long siteId, @Param("langId") Long langId,
                                                                         @Param("platformId") Long platformId);

    @Query(value = "select distinct c.* from categories c inner join category_langs cl on c.id=cl.category_id "
            + "where c.site_id = :siteId and cl.lang_id = :langId and c.deleted_at is null", nativeQuery = true)
    List<Category> findAllBySiteIdAndLangId(@Param("siteId") Long siteId, @Param("langId") Long langId);

    /** The site's own categories (soft-deleted rows are hidden by the entity's restriction). */
    List<Category> findAllBySiteId(Long siteId);

    @Query(value = "SELECT COALESCE(c.read_count, 0) as read_count, c.link_rewrite as link_rewrite "
            + "FROM categories c WHERE c.deleted_at IS NULL "
            + "ORDER BY c.read_count DESC LIMIT :limit", nativeQuery = true)
    List<Map<String, Object>> findTopCategoriesByReadCount(@Param("limit") int limit);
}

