package org.hashtagcms.core.event;

/**
 * Published on a page/category view — the Java counterpart of the PHP {@code UserVisit}
 * event. The default {@code RecordUserVisitListener} increments the read counter; host
 * apps can add their own listeners for analytics.
 *
 * @param type "category" or "page"
 * @param id   the entity id
 */
public record UserVisitEvent(String type, long id) { }
