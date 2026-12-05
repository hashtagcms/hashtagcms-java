package org.hashtagcms.frontend.controller;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;

import java.util.List;

/**
 * An application's own controller for CMS pages, the Java side of PHP's per-category controllers
 * ({@code App\Http\Controllers\<Name>Controller}). A page is handed to the bean whose name (or class name)
 * matches the category's <em>Controller Name</em> set in the admin or, when that is empty, the first URL segment
 * in title case plus {@code Controller}: {@code /my-shop/...} goes to a bean named {@code myShopController}
 * or of class {@code MyShopController}.
 *
 * <p>To render the CMS page with extra data (PHP {@code bindDataForView()} then {@code index()}), call
 * {@link HomeController#renderCategory(String, java.util.Map, HttpServletRequest)}. Return {@code null} to let
 * the CMS render the page as usual.</p>
 */
@FunctionalInterface
public interface CmsPageController {

    /**
     * Handles one request for a page.
     *
     * @param page    the page: its category path, the method segment and the remaining segments
     * @param request the HTTP request
     * @return the response, or {@code null} for the CMS to render the page
     */
    ResponseEntity<String> handle(Page page, HttpServletRequest request) throws Exception;

    /**
     * The page being asked for, after the language and platform segments are removed.
     *
     * @param category the category path, such as {@code blog/my-post}
     * @param method   the second URL segment, or {@code index} (PHP's method name)
     * @param params   the segments after the method (PHP's method arguments)
     * @param found    true when the CMS found the category; false for a URL with no category
     */
    record Page(String category, String method, List<String> params, boolean found) {
    }
}
