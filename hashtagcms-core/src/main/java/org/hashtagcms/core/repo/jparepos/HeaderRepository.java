package org.hashtagcms.core.repo.jparepos;

import org.hashtagcms.core.model.HeaderContent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface HeaderRepository extends JpaRepository<HeaderContent, Integer> {

    @Query(value = "select modules.id, sites.context, modules.headers "
            + "from sites inner join modules on sites.id=modules.site_id "
            + "where headers IS not null and headers <> '' "
            + "and modules.deleted_at is null and sites.deleted_at is null", nativeQuery = true)
    List<HeaderContent> getCmsHeaders();

    /** Number of sites: zero on a database that is migrated but not seeded yet. */
    @Query(value = "select count(*) from sites", nativeQuery = true)
    long countSites();
}
