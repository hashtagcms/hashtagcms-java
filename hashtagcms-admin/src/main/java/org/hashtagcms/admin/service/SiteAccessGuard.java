package org.hashtagcms.admin.service;

import org.hashtagcms.admin.baseoperations.UserOperations;
import org.hashtagcms.core.model.Site;
import org.hashtagcms.core.repo.jparepos.SiteRepository;
import org.springframework.stereotype.Component;

import java.lang.reflect.Field;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Multi-site isolation for record-level admin actions. Listings are limited to the admin's
 * current site by {@code SiteScope}, but edit, getInfo, publish, delete and save work on an
 * id, so they check here that the record's site is one the user may manage: a super admin
 * may manage every site, everyone else only the sites granted to them ({@code site_user}).
 * A user with no site grants keeps access to every site, matching the site switcher
 * ({@code SiteController#getSitesForUsers}), so existing installs don't lock admins out.
 * Records without a site column (languages, countries, sites themselves) are not limited.
 *
 * <p>It also enforces contributor ownership (PHP {@code BaseCmsPolicy::isOwner}): a user whose
 * role is {@code contributor} (and not an admin) may only act on records they created, read from
 * {@code insert_by} or else {@code user_id}. Records with neither column are not limited.
 */
@Component
public class SiteAccessGuard {

    private final UserOperations userOperations;
    private final SiteRepository siteRepository;

    public SiteAccessGuard(UserOperations userOperations, SiteRepository siteRepository) {
        this.userOperations = userOperations;
        this.siteRepository = siteRepository;
    }

    /** True when the current user may manage records of this site (null = not site-bound). */
    public boolean canAccessSite(Object siteId) {
        if (siteId == null) {
            return true;
        }
        Long id;
        try {
            id = siteId instanceof Number n ? n.longValue() : Long.valueOf(siteId.toString().trim());
        } catch (NumberFormatException e) {
            return false;
        }
        if (userOperations.isSuperAdmin()) {
            return true;
        }
        Long userId = userOperations.getUserId();
        if (userId == null) {
            return false;
        }
        List<Long> allowed = allowedSiteIds(userId);
        return allowed.isEmpty() || allowed.contains(id);
    }

    /** True when the current user may manage this record (a row map or an entity). */
    public boolean canAccessRecord(Object record) {
        return record == null || (canAccessSite(siteIdOf(record)) && isOwnerIfContributor(record));
    }

    /** Contributor ownership: true for everyone but a contributor, who must own the record. */
    public boolean isOwnerIfContributor(Object record) {
        if (record == null || !userOperations.isContributorOnly()) {
            return true;
        }
        OwnerField owner = ownerOf(record);
        if (!owner.present()) {
            return true;
        }
        Long userId = userOperations.getUserId();
        if (userId == null || owner.value() == null) {
            return false;
        }
        try {
            long ownerId = owner.value() instanceof Number n ? n.longValue() : Long.parseLong(owner.value().toString().trim());
            return ownerId == userId;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    /** The owner column of a record, and whether the record has one at all. */
    record OwnerField(boolean present, Object value) {}

    static OwnerField ownerOf(Object record) {
        if (record instanceof Map<?, ?> map) {
            for (String key : new String[] {"insert_by", "insertBy", "user_id", "userId"}) {
                if (map.containsKey(key)) {
                    return new OwnerField(true, map.get(key));
                }
            }
            return new OwnerField(false, null);
        }
        for (String name : new String[] {"insertBy", "userId"}) {
            Class<?> c = record.getClass();
            while (c != null && c != Object.class) {
                try {
                    Field f = c.getDeclaredField(name);
                    f.setAccessible(true);
                    return new OwnerField(true, f.get(record));
                } catch (NoSuchFieldException e) {
                    c = c.getSuperclass();
                } catch (IllegalAccessException e) {
                    return new OwnerField(true, null);
                }
            }
        }
        return new OwnerField(false, null);
    }

    /** The sites granted to this user. */
    public List<Long> allowedSiteIds(Long userId) {
        return siteRepository.findSitesByUserId(userId).stream()
                .map(Site::getId)
                .filter(Objects::nonNull)
                .toList();
    }

    /** The record's site id ({@code site_id} / {@code siteId}), or null when it has none. */
    public static Object siteIdOf(Object record) {
        if (record == null) {
            return null;
        }
        if (record instanceof Map<?, ?> map) {
            Object v = map.get("site_id");
            return v != null ? v : map.get("siteId");
        }
        Class<?> c = record.getClass();
        while (c != null && c != Object.class) {
            try {
                Field f = c.getDeclaredField("siteId");
                f.setAccessible(true);
                return f.get(record);
            } catch (NoSuchFieldException e) {
                c = c.getSuperclass();
            } catch (IllegalAccessException e) {
                return null;
            }
        }
        return null;
    }
}
