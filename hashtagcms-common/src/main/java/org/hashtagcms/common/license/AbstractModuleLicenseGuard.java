package org.hashtagcms.common.license;

import jakarta.annotation.PostConstruct;

/**
 * Startup licence check for a licensed add-on. The licensed add-on registers a bean extending
 * this and returning its own slug; at startup it calls
 * {@link LicenseEnforcer#requireLicensed(String)}, which stops startup when the module
 * is not licensed and no trial is active. The free CMS modules (core, api, admin,
 * frontend) never register one.
 *
 * <pre>{@code
 * @Bean
 * AbstractModuleLicenseGuard dataApiLicenseGuard(LicenseEnforcer enforcer) {
 *     return new AbstractModuleLicenseGuard(enforcer) {
 *         protected String slug() { return "data-api"; }
 *     };
 * }
 * }</pre>
 */
public abstract class AbstractModuleLicenseGuard {

    private final LicenseEnforcer enforcer;

    protected AbstractModuleLicenseGuard(LicenseEnforcer enforcer) {
        this.enforcer = enforcer;
    }

    /** @return the license package/feature slug this module requires. */
    protected abstract String slug();

    @PostConstruct
    public void enforce() {
        enforcer.requireLicensed(slug());
    }
}
