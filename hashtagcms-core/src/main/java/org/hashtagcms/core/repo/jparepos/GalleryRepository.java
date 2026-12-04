package org.hashtagcms.core.repo.jparepos;

import org.hashtagcms.core.model.Gallery;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

@Repository
public interface GalleryRepository extends JpaRepository<Gallery, Long> {

    List<Gallery> findBySiteIdAndDeletedAtIsNull(Long siteId);

    @Query("SELECT DISTINCT g.mediaType FROM Gallery g WHERE g.deletedAt IS NULL AND g.mediaType IS NOT NULL")
    List<String> findDistinctMediaType();

    @Query("SELECT DISTINCT g.groupName FROM Gallery g WHERE g.deletedAt IS NULL AND g.groupName IS NOT NULL")
    List<String> findDistinctGroupName();

    List<Gallery> findByMediaTypeAndGroupNameAndDeletedAtIsNullOrderByPositionAsc(String mediaType, String groupName);
}

