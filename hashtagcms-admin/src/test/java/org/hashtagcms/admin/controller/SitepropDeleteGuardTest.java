package org.hashtagcms.admin.controller;

import org.hashtagcms.admin.cmsmodel.SitePropWrapper;
import org.hashtagcms.core.model.SiteProp;
import org.hashtagcms.core.repo.jparepos.SitePropRepository;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

/** Like PHP's SiteProp deleting listener: site_installed can't be deleted from the Site Props module. */
class SitepropDeleteGuardTest {

    @Test
    void siteInstalledIsRefusedOthersAreNot() {
        SitePropRepository repo = mock(SitePropRepository.class);
        SitepropController controller = new SitepropController(mock(SitePropWrapper.class));
        ReflectionTestUtils.setField(controller, "sitePropRepository", repo);

        SiteProp installed = new SiteProp();
        installed.setName("site_installed");
        SiteProp other = new SiteProp();
        other.setName("analytics_key");
        when(repo.findById(1L)).thenReturn(Optional.of(installed));
        when(repo.findById(2L)).thenReturn(Optional.of(other));

        assertThat(controller.deleteDenied(1L)).isEqualTo("This record is used by HashtagCMS itself and cannot be deleted.");
        assertThat(controller.deleteDenied(2L)).isNull();
        assertThat(controller.deleteDenied(99L)).isNull();
    }
}
