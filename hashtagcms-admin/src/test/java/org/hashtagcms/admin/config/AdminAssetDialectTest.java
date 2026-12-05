package org.hashtagcms.admin.config;

import org.junit.jupiter.api.Test;
import org.thymeleaf.context.ITemplateContext;
import org.thymeleaf.engine.TemplateData;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** {@code #adminAssets} exists only in admin templates; frontend templates get null and use {@code h}. */
class AdminAssetDialectTest {

    private final AdminUiConfig ui = new AdminUiConfig(new AdminProperties());
    private final AdminAssetDialect dialect = new AdminAssetDialect(ui);

    private Object build(String template) {
        ITemplateContext ctx = mock(ITemplateContext.class);
        TemplateData data = mock(TemplateData.class);
        when(data.getTemplate()).thenReturn(template);
        when(ctx.getTemplateData()).thenReturn(data);
        return dialect.getExpressionObjectFactory().buildObject(ctx, "adminAssets");
    }

    @Test
    void availableInAdminTemplates() {
        assertSame(ui, build("views/be/modern/index"));
        assertSame(ui, build("/views/be/modern/page/addedit"));
    }

    @Test
    void absentInFrontendTemplates() {
        assertNull(build("views/fe/modern/_layout_/index"));
        assertNull(build("views/fe/modern/errors/404"));
    }
}
