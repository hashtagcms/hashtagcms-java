package org.hashtagcms.admin.controller;

import org.hashtagcms.core.model.Category;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Regression test for the checkbox (hidden+checkbox) binding bug.
 *
 * <p>Checkbox fields render as a hidden input (default "0") followed by a checkbox
 * of the same name (value "1"). When checked, the browser submits BOTH values, but
 * Spring's {@code @RequestParam Map} keeps only the FIRST ("0") — silently dropping
 * every checked checkbox. {@link BaseController#pick} must instead take the LAST
 * submitted value (PHP {@code $_POST} semantics) whenever the raw request carries
 * more than one value for a key.</p>
 */
class BaseControllerPickTest {

    /** Minimal concrete subclass that just exposes the protected {@code pick}. */
    static class TestController extends BaseController<Category, Long> {
        Map<String, Object> pickPublic(Map<String, Object> source, String... keys) {
            return pick(source, keys);
        }
    }

    @AfterEach
    void clearRequest() {
        RequestContextHolder.resetRequestAttributes();
    }

    private void bindRequest(MockHttpServletRequest req) {
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(req));
    }

    @Test
    void checkedCheckbox_takesLastValue_notCollapsedFirst() {
        MockHttpServletRequest req = new MockHttpServletRequest();
        // Browser order for a checked box: hidden "0" then checkbox "1".
        req.addParameter("publish_status", "0", "1");
        req.addParameter("required_login", "0", "1");
        bindRequest(req);

        TestController c = new TestController();
        // Spring's Map binding would have collapsed both to the FIRST value ("0").
        Map<String, Object> collapsed = new HashMap<>();
        collapsed.put("publish_status", "0");
        collapsed.put("required_login", "0");

        Map<String, Object> picked = c.pickPublic(collapsed, "publish_status", "required_login");

        assertEquals("1", picked.get("publish_status"), "checked checkbox must save as 1, not the hidden default 0");
        assertEquals("1", picked.get("required_login"), "checked checkbox must save as 1, not the hidden default 0");
    }

    @Test
    void uncheckedCheckbox_keepsHiddenDefault() {
        MockHttpServletRequest req = new MockHttpServletRequest();
        // Unchecked: only the hidden "0" is submitted (single value).
        req.addParameter("publish_status", "0");
        bindRequest(req);

        TestController c = new TestController();
        Map<String, Object> collapsed = new HashMap<>();
        collapsed.put("publish_status", "0");

        Map<String, Object> picked = c.pickPublic(collapsed, "publish_status");

        assertEquals("0", picked.get("publish_status"), "unchecked checkbox stays at the hidden default 0");
    }

    @Test
    void singleValuedField_isUnaffected() {
        MockHttpServletRequest req = new MockHttpServletRequest();
        req.addParameter("link_rewrite", "home");
        bindRequest(req);

        TestController c = new TestController();
        Map<String, Object> collapsed = new HashMap<>();
        collapsed.put("link_rewrite", "home");

        Map<String, Object> picked = c.pickPublic(collapsed, "link_rewrite");

        assertEquals("home", picked.get("link_rewrite"));
    }

    @Test
    void noActiveRequest_fallsBackToMapValue() {
        // No RequestContextHolder bound (e.g. non-web call) — must not throw.
        TestController c = new TestController();
        Map<String, Object> collapsed = new HashMap<>();
        collapsed.put("publish_status", "1");

        Map<String, Object> picked = c.pickPublic(collapsed, "publish_status");

        assertEquals("1", picked.get("publish_status"));
    }
}
