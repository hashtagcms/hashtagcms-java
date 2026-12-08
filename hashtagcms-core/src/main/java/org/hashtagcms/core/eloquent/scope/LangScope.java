package org.hashtagcms.core.eloquent.scope;

import org.hashtagcms.support.config.Constants;
import org.hashtagcms.core.eloquent.Operator;
import org.hashtagcms.core.eloquent.ReadQueryBuilder;
import jakarta.servlet.http.HttpSession;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

public class LangScope<T> implements GlobalScope<T> {

    @Override
    public void apply(ReadQueryBuilder<T> builder) {
        Long currentLangId = currentLangId();
        if (currentLangId != null) {
            builder.where("lang_id", Operator.EQUALS, currentLangId);
        }
    }

    /** The current language id (session {@code lang_id}, else {@code admin_language_id}), or the default language. */
    public static Long currentLangId() {
        try {
            RequestAttributes attrs = RequestContextHolder.getRequestAttributes();
            if (attrs instanceof ServletRequestAttributes sAttrs) {
                HttpSession session = sAttrs.getRequest().getSession(false);
                if (session != null) {
                    Object langId = session.getAttribute("lang_id");
                    if (langId == null) {
                        langId = session.getAttribute("admin_language_id");
                    }
                    if (langId instanceof Number n) {
                        return n.longValue();
                    } else if (langId != null) {
                        return Long.valueOf(langId.toString());
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return Constants.DEFAULT_LANG_ID;
    }

}

