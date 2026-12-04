package org.hashtagcms.api.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Represents a collection of placeholders used in a theme for modules and hooks.
 * This class groups together placeholders that are used to inject content into
 * specific locations within a theme's templates.
 *
 * <p>Placeholders are used to define dynamic content areas where modules and hooks
 * can be rendered. This class provides a structured way to organize these placeholders
 * by their type (module or hook).</p>
 *
 * <p>Example usage:
 * <pre>
 * ThemePlaceholders placeholders = ThemePlaceholders.builder()
 *     .modulePlaceholders(modulePlaceholderList)
 *     .hookPlaceholders(hookPlaceholderList)
 *     .build();
 * </pre>
 * </p>
 *
 * @see Placeholder
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class ThemePlaceholders {

    /**
     * List of placeholders specifically designated for modules.
     * These placeholders are typically used to define areas in the theme where
     * modules can be dynamically inserted and rendered.
     *
     * <p>Each placeholder in this list represents a location in the theme where
     * a module's content should be injected during rendering.</p>
     *
     * @see Placeholder
     */
    private List<Placeholder> modulePlaceholders;

    /**
     * List of placeholders specifically designated for hooks.
     * These placeholders are used to define areas in the theme where
     * hook-based content can be injected.
     *
     * <p>Hooks are typically used for smaller, more focused pieces of functionality
     * compared to full modules, such as analytics scripts or social media buttons.</p>
     *
     * @see Placeholder
     */
    private List<Placeholder> hookPlaceholders;
}
