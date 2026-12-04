package org.hashtagcms.core.event;

/**
 * Published when a page's content payload has been assembled — the Java counterpart of
 * the PHP {@code PageLoaded} event. Host apps can subscribe with {@code @EventListener}.
 *
 * @param data the assembled page payload (a {@code ContentResponse}); typed as Object to
 *             keep this event in the dependency-free core module
 */
public record PageLoadedEvent(Object data) { }
