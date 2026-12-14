package org.hashtagcms.core.repo.jparepos;

import org.hashtagcms.core.dto.CMSModuleDTO;
import org.hashtagcms.core.model.CMSModules;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface CMSModulesRepository extends JpaRepository<CMSModules, Integer> {


    @Query("""
           SELECT new org.hashtagcms.core.dto.CMSModuleDTO(
               m.id, m.name, m.controllerName, m.subTitle, m.displayName,
               m.parentId, m.iconCss, m.listViewName, m.editViewName, m.position,
               m.createdAt, m.updatedAt, m.deletedAt, m.menuGroup
           )
           FROM CMSModules m order by m.position
           """)
    List<CMSModuleDTO> findAllDTOs();

    CMSModules findByName(String name);

    /** Resolve a module by its controller_name (the admin URL segment, e.g. "country"). */
    CMSModules findByControllerName(String controllerName);
}
