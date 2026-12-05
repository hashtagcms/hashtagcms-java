package org.hashtagcms.admin.config;

import org.springframework.stereotype.Component;
import org.thymeleaf.context.IExpressionContext;
import org.thymeleaf.context.ITemplateContext;
import org.thymeleaf.dialect.AbstractDialect;
import org.thymeleaf.dialect.IExpressionObjectDialect;
import org.thymeleaf.expression.IExpressionObjectFactory;

import java.util.Set;

/**
 * Exposes {@link AdminUiConfig} to every admin template as {@code #adminAssets}, so asset links
 * read {@code th:href="${#adminAssets.asset('css/app.css')}"} (PHP {@code htcms_admin_asset}).
 * An expression object, unlike a {@code @bean} reference, is allowed in {@code href}/{@code src}.
 *
 * <p>Admin only: it exists in templates under the admin views ({@code views/<htcms.admin.theme-base>/},
 * e.g. {@code views/be/}) and is {@code null} anywhere else, so frontend templates use their own
 * helper ({@code h}) and never the admin one.
 */
@Component
public class AdminAssetDialect extends AbstractDialect implements IExpressionObjectDialect {

    private static final String NAME = "adminAssets";

    private final AdminUiConfig uiConfig;

    public AdminAssetDialect(AdminUiConfig uiConfig) {
        super("HashtagCMS admin assets");
        this.uiConfig = uiConfig;
    }

    @Override
    public IExpressionObjectFactory getExpressionObjectFactory() {
        return new IExpressionObjectFactory() {
            @Override
            public Set<String> getAllExpressionObjectNames() {
                return Set.of(NAME);
            }

            @Override
            public Object buildObject(IExpressionContext context, String expressionObjectName) {
                return NAME.equals(expressionObjectName) && isAdminTemplate(context) ? uiConfig : null;
            }

            @Override
            public boolean isCacheable(String expressionObjectName) {
                return true;
            }
        };
    }

    /** True when the template being rendered lives under the admin views. */
    boolean isAdminTemplate(IExpressionContext context) {
        if (!(context instanceof ITemplateContext tc) || tc.getTemplateData() == null) {
            return false;
        }
        String template = tc.getTemplateData().getTemplate();
        String base = uiConfig.getAdmin().getThemeBase();
        if (template == null || base == null || base.isBlank()) {
            return false;
        }
        String t = template.startsWith("/") ? template.substring(1) : template;
        return t.startsWith("views/" + base + "/");
    }
}
