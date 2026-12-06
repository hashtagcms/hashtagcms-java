package org.hashtagcms.common.web;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Names the permission an admin controller method needs, such as {@code download} or {@code export}
 * (PHP: {@code #[AdminAction('download')]}).
 *
 * <p>The admin permission interceptor checks it before the method runs, through the admin policy
 * ({@code PermissionService}): the module must be granted to the user, a read-only grant allows only the
 * actions in {@code htcms.admin.permissions.read-only-actions}, and the user's role must hold the
 * permission. A refused check is a 403.
 * <pre>{@code
 * @AdminAction("download")
 * @GetMapping("/export")
 * public ResponseEntity<?> export() { ... }
 * }</pre>
 * The permission is a row in the {@code permissions} table (Admin > Permissions), given to roles in
 * Admin > Roles rights. A method without the mark is checked by the action its URL implies (read, edit,
 * delete or publish), as before. The mark is also found on the method a subclass overrides.
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface AdminAction {

    /** The permission name, as in the {@code permissions} table. */
    String value();
}
