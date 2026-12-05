package org.hashtagcms.api.service;

import org.hashtagcms.api.dto.HookDataWithModule;
import org.hashtagcms.api.mappers.HookDataWithModuleMapper;
import org.hashtagcms.core.model.Hook;
import org.hashtagcms.core.model.Platform;
import org.hashtagcms.core.model.Site;
import org.hashtagcms.core.repo.jparepos.HookRepository;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/** PHP DataLoader: a category with no modules on its hooks renders with empty hooks instead of a 404. */
class HookInfoServiceEmptyCategoryTest {

    @Test
    void hooksWithoutModulesAreReturnedEmpty() throws Exception {
        Hook header = new Hook();
        header.setId(1L);
        header.setAlias("HOOK_HEADER");
        HookRepository hooks = mock(HookRepository.class);
        when(hooks.findAllByAliases(anyList())).thenReturn(List.of(header));
        ModuleInfoService modules = mock(ModuleInfoService.class);
        when(modules.getModuleSitesForHookIds(any(), any(), any(), anyList(), anyBoolean())).thenReturn(List.of());
        HookDataWithModuleMapper mapper = mock(HookDataWithModuleMapper.class);
        when(mapper.convert(any())).thenAnswer(inv -> {
            HookDataWithModule d = new HookDataWithModule();
            d.setAlias(((Hook) inv.getArgument(0)).getAlias());
            return d;
        });
        HookInfoService service = new HookInfoService();
        ReflectionTestUtils.setField(service, "hookRepository", hooks);
        ReflectionTestUtils.setField(service, "moduleInfoService", modules);
        ReflectionTestUtils.setField(service, "hookDataWithModuleMapper", mapper);

        List<HookDataWithModule> out = service.loadHookData(new Site(), new Platform(), null, null,
                List.of("HOOK_HEADER"), null, true);

        assertThat(out).extracting(HookDataWithModule::getAlias).containsExactly("HOOK_HEADER");
        verify(modules, never()).getModules(any(), any(), any(), anyList(), anyBoolean());
    }
}
