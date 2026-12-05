package org.hashtagcms.api.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;


@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CategoryData implements Serializable {

    /** Primary Key */
    private Long id;

    /** Display name of the category */
    private String name;

    /** URL-friendly version of the category name used in routes */
    private String linkRewrite;

    /** Custom href used in navigation when it differs from {@code linkRewrite}; the web server needs a matching rewrite rule. */
    private String linkNavigation;

    /** Publication status of the category (0 = not published, 1 = published) */
    private Byte publishStatus;

    /** Extra HTML injected into the page head for this category on this site/platform. */
    private String headerContent;

    /** Extra HTML injected before the closing body tag for this category on this site/platform. */
    private String footerContent;

    /** Name of the controller that handles this category (also its URL segment, e.g. {@code blog}). */
    private String controllerName;

    /** Flag (0/1): the category is driven by a special module, named in {@code specialModuleAlias}. */
    private byte hasSomeSpecialModule;

    /** Flag (0/1): the category has a WAP (legacy mobile) version at {@code wapUrl}. */
    private byte hasWap;

    /** Id of the user who created the category. */
    private Long insertBy;

    /** Flag (0/1): mark the category as new in navigation. */
    private byte isNew;

    /** Flag (0/1): the category is a root node of the site tree. */
    private byte isRootCategory;

    /** Flag (0/1): the category is the site's default (home) category. */
    private byte isSiteDefault;

    /** Dynamic URL pattern for the category, e.g. {@code {link_rewrite}} placeholders resolved from the request path. */
    private String linkRewritePattern;

    /** Id of the parent category, or null for a top-level category. */
    private Long parentId;

    /** Number of times the category has been viewed. */
    private Long readCount;

    /** Flag (0/1): visitors must be signed in to view the category. */
    private byte requiredLogin;

    /** Id of the site the category belongs to. */
    private Long siteId;

    /** Alias of the special module used when {@code hasSomeSpecialModule} is 1. */
    private String specialModuleAlias;

    /** URL of the WAP (legacy mobile) version, used when {@code hasWap} is 1. */
    private String wapUrl;

    private long platformId;

    /** Cache group name for this category on this site/platform, used to clear related cache entries together. */
    private String cacheCategory;

    /** Flag (0/1): hide the category from link listings and archives. */
    private byte excludeInListing;

    /** Icon image path for the category on this site/platform. */
    private String icon;

    /** CSS class of the category icon (e.g. an icon-font class). */
    private String iconCss;

    /** Id of the theme for this category; when null the site's default theme is used. */
    private Long themeId;

    /** Title of the category in the requested language. */
    private String title;

    private String excerpt;

    private String content;

    /** Canonical URL for the page ({@code <link rel="canonical">}). */
    private String metaCanonical;

    private String metaDescription;

    /** Meta keywords for search engines. */
    private String metaKeywords;

    /** Robots directive, e.g. {@code index, follow}. */
    private String metaRobots;

    /** Title used in the {@code <title>} tag and search results. */
    private String metaTitle;

    /**
     * Contains URL from which menu for the store is to be loaded.
     */
    private String thirdPartyMappingKey;

    /**
     * Contains URL from which menu fallback is to be loaded in case menu can not be loaded via thirdPartyMappingKey.
     */
    private String b2bMapping;

    /** As the PHP API sends them (its {@code CategoryResource}). */
    private String activeKey;

    private Byte isExternal;

    private String linkRelation;

    private Integer position;

    private Long updateBy;

}