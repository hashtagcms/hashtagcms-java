package org.hashtagcms.frontend.render;

import org.hashtagcms.api.dto.MetaData;
import org.hashtagcms.api.dto.ModuleData;

import java.util.Map;

/**
 * Lets an application add its own variables to the templates the frontend renders, without touching the renderer: the Java counterpart of the PHP
 * {@code View::composer} calls that give a theme's views their view models. Every {@code @Component} implementing this is picked up by {@link PageRenderer}.
 *
 * <p>A template should only print: whatever it needs to decide (a link, a menu, a flag) is worked out here and handed over as a plain object.
 */
public interface PageModelContributor {

    /**
     * Variables for the page layout template ({@code views/fe/<theme>/_layout_/index}) and for the theme's error pages ({@code errors/404}).
     *
     * @param meta the loaded page, or {@code null} on an error page that has none
     */
    default Map<String, Object> forPage(MetaData meta) {
        return Map.of();
    }

    /**
     * Variables for one module's template ({@code views/fe/<theme>/<viewName>}). The module's own {@code data}, {@code module}, {@code site}, {@code lang},
     * {@code category}, {@code h} and {@code auth} are always there; a variable set here with the same name wins over them, one set by the caller
     * (the {@code extras} of {@link PageRenderer#render}) wins over this.
     */
    default Map<String, Object> forModule(ModuleData module, MetaData meta) {
        return Map.of();
    }
}
