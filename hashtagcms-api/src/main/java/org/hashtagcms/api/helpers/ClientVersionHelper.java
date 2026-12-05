package org.hashtagcms.api.helpers;

import org.hashtagcms.api.constants.Constants;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Helper class for extracting version from client type.
 */
@Service
public class ClientVersionHelper {

    @Value("${htcms.api.client-version.android:1.0.0}")
    private String androidVersion;

    @Value("${htcms.api.client-version.ios:1.0.0}")
    private String iosVersion;

    /**
     * Determine version type vh(version higher) or vl(version lower) from client type header,
     * version in client type is compared with base version specified in config properties.
     *
     * @param clientType A string containing the client type and version in the format "platform-version"
     *                  (e.g., "android-1.2.3" or "ios-2.0.1")
     * @return Constants.V_H if the client version is high enough, Constants.V_L otherwise
     * @throws ArrayIndexOutOfBoundsException if the version string is not in the expected format
     * @throws NumberFormatException if version components cannot be parsed as integers
     */
    public String versionHelper(final String clientType) {
        final String platform = findPlatform(clientType);
        boolean flag = platform.equals(Constants.PWA);

        if (flag) {
            return Constants.V_H;
        }

        final String baseVersion = getClientBaseVersion(clientType);
        String[] currentClientVer = clientType.substring(clientType.lastIndexOf("-") + 1).split("\\.");
        String[] baseClientVer = baseVersion.split("\\.");

        return isCurrentVersionHigh(currentClientVer, baseClientVer) ? Constants.V_H : Constants.V_L;
    }

    /**
     * Private Helper Function.
     * Identifies the platform from the client type string.
     *
     * @param clientType The client type string to analyze
     * @return A string representing the platform (Constants.IOS, Constants.ANDROID, or Constants.PWA)
     */
    private String findPlatform(final String clientType) {
        String clientTypeLower = clientType.toLowerCase();

        if (clientTypeLower.contains(Constants.IOS) || clientTypeLower.contains(Constants.IPHONE)) {
            return Constants.IOS;
        } else if (clientTypeLower.contains(Constants.ANDROID)) {
            return Constants.ANDROID;
        } else {
            return Constants.PWA;
        }
    }

    /**
     * Private Helper Function.
     * Retrieves base version for the client's platform.
     *
     * @param clientType The client type string used to determine the platform
     * @return The minimum required version string for the client's platform
     */
    private String getClientBaseVersion(final String clientType) {
        return clientType.toLowerCase().contains(Constants.IOS) || clientType.toLowerCase().contains(Constants.IPHONE)
                ? androidVersion : iosVersion;
    }

    /**
     * Compares version numbers to determine if the client version is greater than the base version.
     * Version numbers are compared as MAJOR.MINOR.PATCH where each component is a number.
     *
     * @param clientVersion The client's version as an array of strings [MAJOR, MINOR, PATCH]
     * @param staticVersion The minimum required version as an array of strings [MAJOR, MINOR, PATCH]
     * @return true if client version is greater than or equal to the base version, false otherwise
     * @throws NumberFormatException if any version component cannot be parsed as an integer
     */
    private boolean isCurrentVersionHigh(final String[] clientVersion, final String[] staticVersion) {
        if (Integer.parseInt(clientVersion[0]) > Integer.parseInt(staticVersion[0])) {
            return true;
        } else if (Integer.parseInt(clientVersion[0]) == Integer.parseInt(staticVersion[0])
                && Integer.parseInt(clientVersion[1]) > Integer.parseInt(staticVersion[1])) {
            return true;
        } else return Integer.parseInt(clientVersion[0]) == Integer.parseInt(staticVersion[0])
                && Integer.parseInt(clientVersion[1]) == Integer.parseInt(staticVersion[1])
                && Integer.parseInt(clientVersion[2]) >= Integer.parseInt(staticVersion[2]);
    }

}
