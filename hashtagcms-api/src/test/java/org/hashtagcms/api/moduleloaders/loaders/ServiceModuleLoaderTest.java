package org.hashtagcms.api.moduleloaders.loaders;

import org.hashtagcms.api.dto.LoadedModule;
import org.hashtagcms.api.dto.ModuleLoaderContext;
import org.hashtagcms.api.helpers.ModuleLoaderHelper;
import org.hashtagcms.api.mappers.LoadedModuleMapper;
import org.hashtagcms.core.model.Module;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** PHP getServiceModule calls the service whatever the module's individual_cache is. */
class ServiceModuleLoaderTest {

    @Test
    void callsTheServiceEvenWhenIndividualCacheIsOn() throws Exception {
        Module module = new Module();
        module.setId(3L);
        module.setAlias("WEATHER");
        module.setDataHandler("https://svc.test/weather");
        LoadedModule loaded = new LoadedModule();
        loaded.setIndividualCache((byte) 1);

        LoadedModuleMapper mapper = mock(LoadedModuleMapper.class);
        when(mapper.convertToLoadedModule(module)).thenReturn(loaded);
        ModuleLoaderHelper helper = mock(ModuleLoaderHelper.class);
        when(helper.callModuleService(eq(loaded), eq(module), any(), eq("https://svc.test/weather"))).thenReturn("{\"t\":30}");

        ServiceModuleLoader loader = new ServiceModuleLoader();
        ReflectionTestUtils.setField(loader, "moduleMapper", mapper);
        ReflectionTestUtils.setField(loader, "moduleLoaderHelper", helper);

        LoadedModule result = loader.load(module, new ModuleLoaderContext(), Map.of(), false);
        assertThat(result.getData()).isEqualTo("{\"t\":30}");
        assertThat(result.getError()).isNull();
    }
}
