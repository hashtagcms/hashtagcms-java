/**
 * The three gateways the frontend reads and writes through, so it never touches a repository, JDBC or HTTP itself.
 *
 * <ul>
 *   <li>{@link org.hashtagcms.api.gateway.ContentGateway}: sites, language and platform checks, blog lists.</li>
 *   <li>{@link org.hashtagcms.api.gateway.InteractionGateway}: contact form, newsletter, comments, analytics.</li>
 *   <li>{@link org.hashtagcms.api.gateway.UserGateway}: register, profile, password reset.</li>
 * </ul>
 *
 * <p>Page data and the site config stay on {@link org.hashtagcms.api.spi.LoadDataProvider}.</p>
 *
 * <p>Each gateway has two implementations, chosen by {@code htcms.frontend.data.mode}
 * ({@link org.hashtagcms.api.spi.FrontendDataMode}): in {@code database} mode the API module's services, in the same
 * process; in {@code api} mode HTTP calls to the API. A consumer can replace any gateway with its own bean.</p>
 *
 * <p>Sites are named by their context (as in every API call), so the same call works in both modes; a blank context
 * means the default site. Rows are {@code Map}s with the keys each method names, which are the keys the matching API
 * returns.</p>
 */
package org.hashtagcms.api.gateway;
