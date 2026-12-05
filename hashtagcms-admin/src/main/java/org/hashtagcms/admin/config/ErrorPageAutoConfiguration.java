package org.hashtagcms.admin.config;

import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.web.error.ErrorAttributeOptions;
import org.springframework.boot.webmvc.autoconfigure.error.ErrorMvcAutoConfiguration;
import org.springframework.boot.webmvc.error.DefaultErrorAttributes;
import org.springframework.boot.webmvc.error.ErrorAttributes;
import org.springframework.context.annotation.Bean;
import org.springframework.web.context.request.WebRequest;

import java.util.Map;

/**
 * Error pages in place of Spring's "Whitelabel Error Page". The page itself is {@code templates/error.html}: the status
 * and a short message, like Laravel's default error page that PHP HashtagCMS shows for {@code abort(403, ...)}.
 *
 * <p>The message given to {@code sendError} (for example "User does not have access to any sites.") is shown for
 * 4xx statuses only. For 5xx it is left out, so exception text never reaches the browser or a JSON error body.</p>
 */
@AutoConfiguration(before = ErrorMvcAutoConfiguration.class)
public class ErrorPageAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean(ErrorAttributes.class)
    public ErrorAttributes errorAttributes() {
        return new ClientErrorMessageAttributes();
    }

    /** Spring's error attributes, with the message kept for client errors (4xx) and dropped otherwise. */
    public static class ClientErrorMessageAttributes extends DefaultErrorAttributes {
        @Override
        public Map<String, Object> getErrorAttributes(WebRequest webRequest, ErrorAttributeOptions options) {
            Map<String, Object> attributes = super.getErrorAttributes(webRequest,
                    options.including(ErrorAttributeOptions.Include.MESSAGE));
            Object status = attributes.get("status");
            boolean clientError = status instanceof Integer code && code >= 400 && code < 500;
            if (!clientError && !options.isIncluded(ErrorAttributeOptions.Include.MESSAGE)) {
                attributes.remove("message");
            }
            return attributes;
        }
    }
}
