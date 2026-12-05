package org.hashtagcms.admin.config;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.assertj.core.api.Assertions.assertThat;

/** The permission action derived from an admin request: edit forms need edit rights even on GET (as in PHP). */
class AdminPermissionInterceptorActionTest {

    private static String action(String method, String uri, String module) {
        MockHttpServletRequest req = new MockHttpServletRequest(method, uri);
        return AdminPermissionInterceptor.resolveAction(req, module);
    }

    @Test
    void editFormsNeedEditOnGet() {
        assertThat(action("GET", "/hashtag-cms/admin/page/create", "page")).isEqualTo("edit");
        assertThat(action("GET", "/hashtag-cms/admin/page/add", "page")).isEqualTo("edit");
        assertThat(action("GET", "/hashtag-cms/admin/page/edit/2", "page")).isEqualTo("edit");
        assertThat(action("GET", "/admin/site/copysite", "site")).isEqualTo("edit");
        assertThat(action("GET", "/admin/author/permission/5", "author")).isEqualTo("edit");
    }

    @Test
    void listingsAndLookupsStayRead() {
        assertThat(action("GET", "/hashtag-cms/admin/page", "page")).isEqualTo("read");
        assertThat(action("GET", "/hashtag-cms/admin/page/search", "page")).isEqualTo("read");
        assertThat(action("GET", "/admin/site/settings/1", "site")).isEqualTo("read"); // PHP: checkPolicy('read')
        assertThat(action("GET", "/admin/site/getBySite/1", "site")).isEqualTo("read");
        // a record whose name merely contains "edit" is not the edit form
        assertThat(action("GET", "/admin/editor/list", "editor")).isEqualTo("read");
    }

    @Test
    void writesKeepTheirActions() {
        assertThat(action("POST", "/admin/page/store", "page")).isEqualTo("edit");
        assertThat(action("POST", "/admin/page/destroy/3", "page")).isEqualTo("delete");
        assertThat(action("POST", "/admin/page/publish/3/1", "page")).isEqualTo("publish");
    }

    @Test
    void actionSegmentIsTheSegmentAfterTheModule() {
        assertThat(AdminPermissionInterceptor.actionSegment("/x/admin/page/Edit/2", "page")).isEqualTo("edit");
        assertThat(AdminPermissionInterceptor.actionSegment("/x/admin/page", "page")).isEmpty();
    }
}
