package org.hashtagcms.core.event;

import org.hashtagcms.core.model.Module;

/**
 * Published when a CMS module has been loaded/computed (cache miss) — the Java
 * counterpart of the PHP {@code ModuleLoaded} event. Host apps can subscribe with
 * {@code @EventListener} to observe or post-process loaded modules.
 *
 * @param module     the module definition that was loaded
 * @param moduleData the loaded module payload (a {@code LoadedModule}); typed as Object
 *                   to keep this event in the dependency-free core module
 */
public record ModuleLoadedEvent(Module module, Object moduleData) { }
