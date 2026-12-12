package org.hashtagcms.api.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * What a site's sitemap lists (the API's {@code sites/v1/sitemap}, PHP {@code SitemapLoader}): every public page with
 * its platform, path and languages, plus the site defaults a frontend needs to build each address with
 * {@code CanonicalUrl}. The JSON names are PHP's.
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class SitemapData implements Serializable {

    private String domain;
    private String canonicalBase;
    private String defaultLang;
    private String defaultPlatform;
    private String defaultCategory;
    @Builder.Default
    private List<String> langs = new ArrayList<>();
    @Builder.Default
    private List<String> platforms = new ArrayList<>();
    @Builder.Default
    private List<Url> urls = new ArrayList<>();

    /** One page: its platform, its path (blank for the site root), the languages it is listed in, and its last change (yyyy-MM-dd). */
    @Data
    @AllArgsConstructor
    @NoArgsConstructor
    public static class Url implements Serializable {
        private String platform;
        private String path;
        private List<String> langs = new ArrayList<>();
        private String lastmod;
    }
}
