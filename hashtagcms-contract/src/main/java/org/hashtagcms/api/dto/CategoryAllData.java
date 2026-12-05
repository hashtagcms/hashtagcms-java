package org.hashtagcms.api.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

@Data
@AllArgsConstructor
@NoArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class CategoryAllData implements Serializable {

    /** 
     * Unique identifier for the category.
     */
    private Long id;

    /** Name of the controller that handles this category (also its URL segment, e.g. {@code blog}). */
    private String controllerName;

    /** Flag (0/1): the category is driven by a special module, named in {@code specialModuleAlias}. */
    private Byte hasSomeSpecialModule;

    /** Flag (0/1): the category has a WAP (legacy mobile) version at {@code wapUrl}. */
    private Byte hasWap;

    /** 
     * ID of the user who created this category.
     * This is used for auditing and tracking purposes.
     */
    private Long insertBy;

    /** Flag (0/1): mark the category as new in navigation. */
    private Byte isNew;

    /** Flag (0/1): the category is a root node of the site tree. */
    private Byte isRootCategory;

    /** Flag (0/1): the category is the site's default (home) category. */
    private Byte isSiteDefault;

    /** Custom href used in navigation when it differs from {@code linkRewrite}; the web server needs a matching rewrite rule. */
    private String linkNavigation;

    /** 
     * URL-friendly version of the category name.
     * This is used in the URL to make it more readable and SEO-friendly.
     */
    private String linkRewrite;

    /** Dynamic URL pattern for the category, e.g. {@code {link_rewrite}} placeholders resolved from the request path. */
    private String linkRewritePattern;

    /** Id of the parent category, or null for a top-level category. */
    private Long parentId;

    /** Publication status of the category (0 = not published, 1 = published). */
    private Byte publishStatus;

    /** Number of times the category has been viewed. */
    private Long readCount;

    /** Flag (0/1): visitors must be signed in to view the category. */
    private Byte requiredLogin;

    /** Id of the site the category belongs to. */
    private Long siteId;

    /** Alias of the special module used when {@code hasSomeSpecialModule} is 1. */
    private String specialModuleAlias;

    /** URL of the WAP (legacy mobile) version, used when {@code hasWap} is 1. */
    private String wapUrl;

    /** 
     * Short description or summary of the category.
     * This is typically used in category listings and meta descriptions.
     */
    private String excerpt;

    /** Id of the language of the localized fields. */
    private Long langId;

    /** Title of the category in the requested language. */
    private String title;

    /** 
     * Name of the category.
     * This is an alternative to the title, often used for internal reference.
     */
    private String name;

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

    private String content;
}
