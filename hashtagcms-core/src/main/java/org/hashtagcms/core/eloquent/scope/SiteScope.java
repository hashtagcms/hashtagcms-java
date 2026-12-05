package org.hashtagcms.core.eloquent.scope;

import org.hashtagcms.support.config.Constants;
import org.hashtagcms.core.eloquent.Operator;
import org.hashtagcms.core.eloquent.ReadQueryBuilder;
import jakarta.servlet.http.HttpSession;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * Limits a query to the site chosen in the admin (PHP {@code SiteScope} with
 * {@code htcms_get_siteId_for_admin()}): the {@code admin_site_id} session attribute that
 * the admin site switcher sets, falling back to {@link Constants#DEFAULT_SITE_ID} when there
 * is no request, no session or no site chosen yet, as PHP falls back to 1.
 */
public class SiteScope<T> implements GlobalScope<T> {

    /** Session attribute holding the admin's current site id (set by the admin site switcher). */
    public static final String SESSION_ATTRIBUTE = "admin_site_id";

    @Override
    public void apply(ReadQueryBuilder<T> builder) {
        builder.where("site_id", Operator.EQUALS, currentSiteId());
    }

    /** The admin's current site id, or the default site. */
    public static Long currentSiteId() {
        try {
            RequestAttributes attrs = RequestContextHolder.getRequestAttributes();
            if (attrs instanceof ServletRequestAttributes sAttrs) {
                HttpSession session = sAttrs.getRequest().getSession(false);
                Object siteId = session != null ? session.getAttribute(SESSION_ATTRIBUTE) : null;
                if (siteId instanceof Number n) {
                    return n.longValue();
                }
                if (siteId != null && !siteId.toString().isBlank()) {
                    return Long.valueOf(siteId.toString().trim());
                }
            }
        } catch (RuntimeException ignored) {
            // No usable request or a malformed value: use the default site, like PHP.
        }
        return Constants.DEFAULT_SITE_ID;
    }
}
