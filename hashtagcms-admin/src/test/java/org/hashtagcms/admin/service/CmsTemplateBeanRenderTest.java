package org.hashtagcms.admin.service;

import org.junit.jupiter.api.Test;
import org.springframework.context.support.StaticApplicationContext;
import org.thymeleaf.context.Context;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templateresolver.StringTemplateResolver;
import org.thymeleaf.spring6.expression.ThymeleafEvaluationContext;

import static org.assertj.core.api.Assertions.assertThat;

/** ${@cms.can(...)} renders in the places the docs show it. */
class CmsTemplateBeanRenderTest {

    public static class FakeCms {
        public boolean can(String action) { return "download".equals(action); }
    }

    private String render(String template) {
        StaticApplicationContext ctx = new StaticApplicationContext();
        ctx.registerSingleton("cms", FakeCms.class);
        ctx.refresh();
        SpringTemplateEngine engine = new SpringTemplateEngine();
        engine.setTemplateResolver(new StringTemplateResolver());
        Context c = new Context();
        c.setVariable(ThymeleafEvaluationContext.THYMELEAF_EVALUATION_CONTEXT_CONTEXT_VARIABLE_NAME,
                new ThymeleafEvaluationContext(ctx, null));
        return engine.process(template, c);
    }

    @Test
    void thIf() {
        assertThat(render("<a th:if=\"${@cms.can('download')}\">D</a><a th:if=\"${@cms.can('export')}\">E</a>"))
                .isEqualTo("<a>D</a>");
    }

    @Test
    void thWithThenDataAttribute() {
        assertThat(render("<p th:with=\"d=${@cms.can('download')}\" th:data-x=\"${d ? 'true' : 'false'}\"></p>"))
                .isEqualTo("<p data-x=\"true\"></p>");
    }

    /** Thymeleaf 3.1 refuses bean references in th:data-* (restricted mode): go through th:with, as above. */
    @Test
    void dataAttributeDirectIsRefusedByThymeleaf() {
        org.assertj.core.api.Assertions.assertThatThrownBy(() ->
                render("<p th:data-x=\"${@cms.can('download') ? 'true' : 'false'}\"></p>"))
                .hasStackTraceContaining("forbidden in this context");
    }
}
