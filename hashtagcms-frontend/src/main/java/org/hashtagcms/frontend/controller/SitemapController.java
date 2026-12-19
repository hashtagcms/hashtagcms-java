package org.hashtagcms.frontend.controller;

import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.hashtagcms.api.dto.SitemapData;
import org.hashtagcms.api.spi.LoadDataProvider;
import org.hashtagcms.frontend.web.SiteResolver;
import org.hashtagcms.support.web.SitemapXml;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ResponseBody;

/**
 * {@code /sitemap.xml} for the site on the request's domain (PHP {@code SitemapController}): its canonical URLs, from
 * the database or, in {@code api} mode, from the API's {@code sites/v1/sitemap}. Off with {@code htcms.seo.sitemap=false}.
 */
@Slf4j
@Controller
@org.hashtagcms.frontend.config.ConditionalOnFrontendPublicRoutes
public class SitemapController {

    private static final MediaType XML_UTF8 = new MediaType(MediaType.APPLICATION_XML, java.nio.charset.StandardCharsets.UTF_8);

    private final LoadDataProvider loadDataProvider;
    private final SiteResolver siteResolver;

    @Value("${htcms.seo.sitemap:true}")
    private boolean enabled = true;

    @Value("${htcms.seo.hreflang:true}")
    private boolean hreflang = true;

    public SitemapController(LoadDataProvider loadDataProvider, SiteResolver siteResolver) {
        this.loadDataProvider = loadDataProvider;
        this.siteResolver = siteResolver;
    }

    @GetMapping("/sitemap.xml")
    @ResponseBody
    public ResponseEntity<String> sitemap(HttpServletRequest request) {
        if (!enabled) {
            return ResponseEntity.notFound().build();
        }
        String site = siteResolver.context(request);
        if (site == null || site.isBlank()) {
            return ResponseEntity.notFound().build();
        }
        SitemapData data;
        try {
            data = loadDataProvider.sitemap(site, false);
        } catch (org.hashtagcms.support.exceptions.ResourceNotFoundException none) {
            return ResponseEntity.notFound().build();
        } catch (Exception e) {
            log.warn("[frontend] sitemap not loaded for '{}': {}", site, e.getMessage());
            return ResponseEntity.status(503).build();
        }
        if (data == null) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok().contentType(XML_UTF8).body(SitemapXml.render(data, request, hreflang));
    }
}
