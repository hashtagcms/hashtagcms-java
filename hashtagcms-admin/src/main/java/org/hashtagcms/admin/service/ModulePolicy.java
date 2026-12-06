package org.hashtagcms.admin.service;

import java.util.function.BooleanSupplier;

/**
 * A module's own access rules, the Java form of a PHP policy that extends {@code BaseCmsPolicy}
 * (see PHP's {@code CustomModulePolicy.php.example}). Register an implementation as a Spring bean
 * and {@link PermissionService} asks it, instead of the standard rules, about its module.
 *
 * <p>Admins and super admins are let through before a module policy is asked, as PHP's
 * {@code BaseCmsPolicy::before()} does. Call {@link PolicyCheck#standard()} to start from the
 * standard answer and add to it:
 * <pre>{@code
 * @Component
 * class InvoicePolicy implements ModulePolicy {
 *     public String module() { return "invoice"; }
 *     public boolean allows(PolicyCheck check) {
 *         if ("delete".equals(check.action())) return false; // invoices are never deleted
 *         return check.standard();
 *     }
 * }
 * }</pre>
 */
public interface ModulePolicy {

    /** The module's {@code controller_name} (its admin URL segment), such as {@code "page"}. */
    String module();

    /** Whether the check is allowed. */
    boolean allows(PolicyCheck check);

    /**
     * One permission question: may {@code userId} perform {@code action} on {@code module}, and on
     * {@code record} when one is given (null for a check made before the record is loaded).
     */
    record PolicyCheck(Long userId, String module, String action, Object record, BooleanSupplier standardRules) {
        /** The answer of the standard rules (PHP {@code BaseCmsPolicy::canPerform}). */
        public boolean standard() {
            return standardRules.getAsBoolean();
        }
    }
}
