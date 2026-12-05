package org.hashtagcms.support.security;

/**
 * What the CMS needs to know about a signed-in user, whichever way they signed in: the database user
 * ({@code CustomUserDetails} in core) or a visitor signed in through the API ({@code VisitorPrincipal} in the
 * frontend). Lets code that has no database, such as a frontend in {@code api} mode, read the user.
 */
public interface CmsPrincipal {

    /** The account id. */
    Long getUserId();

    /** The name to show, or null. */
    String getDisplayName();

    /** Whether the user is staff (goes to the admin after login). */
    boolean isStaff();
}
