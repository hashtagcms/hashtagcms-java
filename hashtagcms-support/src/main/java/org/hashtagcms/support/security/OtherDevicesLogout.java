package org.hashtagcms.support.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * "Log out other devices" for the signed-in user: ends their other sessions and remember-me cookies, keeping this
 * browser signed in. Provided by core (database users); absent in a website that runs on the API alone.
 */
public interface OtherDevicesLogout {

    /** @return how many other sessions were ended, or -1 when nobody is signed in */
    int logoutOtherDevices(HttpServletRequest request, HttpServletResponse response);
}
