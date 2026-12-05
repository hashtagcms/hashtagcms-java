package org.hashtagcms.admin.config;

import jakarta.servlet.RequestDispatcher;
import org.junit.jupiter.api.Test;
import org.springframework.boot.web.error.ErrorAttributeOptions;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.ServletWebRequest;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** The error page shows the message for 4xx only, so 5xx exception text never leaks. */
class ErrorPageAutoConfigurationTest {

    private static Map<String, Object> attributes(int status, String message, ErrorAttributeOptions options) {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/admin");
        request.setAttribute(RequestDispatcher.ERROR_STATUS_CODE, status);
        request.setAttribute(RequestDispatcher.ERROR_MESSAGE, message);
        return new ErrorPageAutoConfiguration.ClientErrorMessageAttributes()
                .getErrorAttributes(new ServletWebRequest(request), options);
    }

    @Test
    void clientErrorsKeepTheirMessage() {
        Map<String, Object> a = attributes(403, AdminPermissionInterceptor.NO_SITES, ErrorAttributeOptions.defaults());
        assertThat(a).containsEntry("status", 403).containsEntry("message", AdminPermissionInterceptor.NO_SITES);
    }

    @Test
    void serverErrorsDropTheMessageUnlessAskedFor() {
        assertThat(attributes(500, "java.sql.SQLException: secret", ErrorAttributeOptions.defaults())).doesNotContainKey("message");
        assertThat(attributes(500, "boom", ErrorAttributeOptions.of(ErrorAttributeOptions.Include.MESSAGE)))
                .containsEntry("message", "boom");
    }

    @Test
    void replacesSpringsErrorAttributesBeforeErrorMvcRuns() {
        new org.springframework.boot.test.context.runner.WebApplicationContextRunner()
                .withConfiguration(org.springframework.boot.autoconfigure.AutoConfigurations.of(
                        org.springframework.boot.webmvc.autoconfigure.DispatcherServletAutoConfiguration.class,
                        org.springframework.boot.webmvc.autoconfigure.error.ErrorMvcAutoConfiguration.class,
                        ErrorPageAutoConfiguration.class))
                .run(ctx -> assertThat(ctx.getBean(org.springframework.boot.webmvc.error.ErrorAttributes.class))
                        .isInstanceOf(ErrorPageAutoConfiguration.ClientErrorMessageAttributes.class));
    }

    @Test
    void templateShowsTheStatusAndTheClientMessage() {
        org.thymeleaf.templateresolver.ClassLoaderTemplateResolver resolver = new org.thymeleaf.templateresolver.ClassLoaderTemplateResolver();
        resolver.setPrefix("templates/");
        resolver.setSuffix(".html");
        org.thymeleaf.spring6.SpringTemplateEngine engine = new org.thymeleaf.spring6.SpringTemplateEngine();
        engine.setTemplateResolver(resolver);
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/app/admin");
        req.setContextPath("/app");
        var exchange = org.thymeleaf.web.servlet.JakartaServletWebApplication
                .buildApplication(new org.springframework.mock.web.MockServletContext())
                .buildExchange(req, new org.springframework.mock.web.MockHttpServletResponse());
        org.thymeleaf.context.WebContext ctx = new org.thymeleaf.context.WebContext(exchange);
        ctx.setVariable("status", 403);
        ctx.setVariable("error", "Forbidden");
        ctx.setVariable("message", AdminPermissionInterceptor.NO_SITES);
        String html = engine.process("error", ctx);
        assertThat(html).contains("href=\"/app/\"").contains(">403<").contains(AdminPermissionInterceptor.NO_SITES).doesNotContain("Whitelabel");

        ctx.setVariable("status", 500);
        ctx.setVariable("error", "Internal Server Error");
        ctx.setVariable("message", "java.sql.SQLException: secret");
        assertThat(engine.process("error", ctx)).contains("Internal Server Error").doesNotContain("secret");
    }
}
