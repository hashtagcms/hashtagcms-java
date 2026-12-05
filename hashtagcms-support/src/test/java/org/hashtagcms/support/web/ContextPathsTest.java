package org.hashtagcms.support.web;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ContextPathsTest {

    @Test
    void rootContextNormalisesToEmpty() {
        assertEquals("", ContextPaths.normalize(null));
        assertEquals("", ContextPaths.normalize(""));
        assertEquals("", ContextPaths.normalize("/"));
        assertEquals("", ContextPaths.normalize(" // "));
    }

    @Test
    void namedContextKeepsOneLeadingSlashAndNoTrailingSlash() {
        assertEquals("/hashtag-cms", ContextPaths.normalize("/hashtag-cms"));
        assertEquals("/hashtag-cms", ContextPaths.normalize("hashtag-cms/"));
    }

    @Test
    void joinNeverProducesDoubleSlash() {
        assertEquals("/admin", ContextPaths.join("/", "/admin"));
        assertEquals("/admin", ContextPaths.join("", "admin"));
        assertEquals("/hashtag-cms/admin", ContextPaths.join("/hashtag-cms/", "/admin/"));
        assertEquals("/api/v1", ContextPaths.join("/", "api/v1"));
    }
}
