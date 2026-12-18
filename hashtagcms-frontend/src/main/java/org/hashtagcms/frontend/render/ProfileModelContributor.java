package org.hashtagcms.frontend.render;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.hashtagcms.api.dto.MetaData;
import org.hashtagcms.api.dto.ModuleData;
import org.hashtagcms.api.gateway.UserGateway;
import org.hashtagcms.frontend.security.CurrentVisitor;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Gives the theme's {@code profile} view what the PHP {@code ProfileController::index} gives its Blade view: the signed-in visitor's
 * {@code user} ({@code name}, {@code email}), their {@code profile} fields and the {@code genders} to choose from. A guest gets
 * {@code user = null}, and the view shows its "log in" card. Without this the view had nothing to fill a form with, so it showed none.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ProfileModelContributor implements PageModelContributor {

    private final UserGateway userGateway;
    private final org.springframework.beans.factory.ObjectProvider<org.hashtagcms.support.security.OtherDevicesLogout> otherDevicesLogout;

    @Override
    public Map<String, Object> forModule(ModuleData module, MetaData meta) {
        if (module == null || !"profile".equalsIgnoreCase(String.valueOf(module.getViewName()))) {
            return Map.of();
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("user", null);
        out.put("profile", Map.of());
        out.put("genders", List.of());
        out.put("canLogoutOtherDevices", otherDevicesLogout.getIfAvailable() != null);
        UserGateway.UserSession visitor = CurrentVisitor.session();
        if (visitor == null) {
            return out;
        }
        try {
            Map<String, Object> data = userGateway.profile(visitor);
            Object user = data.get("user");
            out.put("user", user instanceof Map<?, ?> m && !m.isEmpty() ? user : null);
            Object profile = data.get("profile");
            out.put("profile", profile instanceof Map<?, ?> ? normalise((Map<?, ?>) profile) : Map.of());
            Object genders = data.get("genders");
            out.put("genders", genders instanceof List<?> ? genders : List.of());
        } catch (RuntimeException e) {
            log.warn("[frontend] could not load the visitor's profile: {}", e.getMessage());
        }
        return out;
    }

    /** Every value as text, and the date as {@code yyyy-MM-dd}, which is what {@code <input type="date">} takes. */
    private static Map<String, String> normalise(Map<?, ?> profile) {
        Map<String, String> out = new LinkedHashMap<>();
        profile.forEach((k, v) -> {
            String text = v == null ? "" : String.valueOf(v);
            if ("date_of_birth".equals(String.valueOf(k)) && text.length() > 10) {
                text = text.substring(0, 10);
            }
            out.put(String.valueOf(k), text);
        });
        return out;
    }
}
