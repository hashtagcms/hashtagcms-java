package org.hashtagcms.support.security;

/**
 * A per-user value mixed into the remember-me cookie's signature (core: the user's {@code users.remember_token}).
 * Changing it makes every remember-me cookie the user holds stop working, which is how "log out other devices"
 * reaches browsers that would otherwise sign straight back in. A user with no value keeps the plain signature.
 */
@FunctionalInterface
public interface RememberMeStamp {

    /** The stamp for this username (the email), or null when there is none. */
    String stamp(String username);
}
