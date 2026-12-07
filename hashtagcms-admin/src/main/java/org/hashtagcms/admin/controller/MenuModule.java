package org.hashtagcms.admin.controller;

import jakarta.servlet.http.HttpServletRequest;

/**
 * Settings, Layout, Localization and Pages Manager are menus of other modules: they have nothing to add or edit.
 * A typed {@code /create} or {@code /edit} URL on them goes to the module itself, as in the PHP edition, where it
 * used to answer 404.
 */
final class MenuModule {

    private MenuModule() {
    }

    /** {@code redirect:} to the module's own page, whatever admin prefix the request came in on. */
    static String redirectToIndex(HttpServletRequest request, String module) {
        String uri = request.getRequestURI();
        String context = request.getContextPath();
        if (context != null && !context.isEmpty() && uri.startsWith(context)) {
            uri = uri.substring(context.length());
        }
        int at = uri.indexOf("/" + module + "/");
        String index = at < 0 ? uri : uri.substring(0, at + module.length() + 1);
        return "redirect:" + index; // Spring adds the context path to "redirect:/..." itself
    }
}
