package org.hashtagcms.api.moduleloaders.loaders;

import org.hashtagcms.api.dto.LoadedModule;
import org.hashtagcms.api.dto.ModuleLoaderContext;
import org.hashtagcms.api.helpers.ModuleLoaderHelper;
import org.hashtagcms.api.mappers.LoadedModuleMapper;
import org.hashtagcms.core.db.NamedDataSources;
import org.hashtagcms.core.model.Module;
import org.hashtagcms.core.repo.GenericQueryRepository;
import org.hashtagcms.support.config.Constants;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** PHP ModuleLoader::queryConnection: Query and QueryService modules run on the database their Description names. */
class QueryModuleConnectionTest {

    private final GenericQueryRepository repository = mock(GenericQueryRepository.class);
    private final NamedDataSources sources = mock(NamedDataSources.class);
    private final ModuleLoaderHelper helper = mock(ModuleLoaderHelper.class);

    QueryModuleConnectionTest() {
        when(sources.connectionFor(any())).thenReturn(Optional.empty());
        when(sources.connectionFor("reports")).thenReturn(Optional.of("reports"));
        when(helper.getArgsMap(any(), any())).thenReturn(new HashMap<>());
        when(repository.runQuery(anyString(), anyMap(), any())).thenReturn(List.of(Map.of("page", "home")));
    }

    private Module module(String description) {
        Module m = new Module();
        m.setId(1L);
        m.setAlias("STATS");
        m.setDescription(description);
        m.setDataHandler("SELECT page FROM visits");
        m.setQueryStatement("SELECT page FROM visits");
        m.setQueryAs(Constants.DATA);
        m.setMethodType("GET");
        return m;
    }

    private LoadedModule loadQuery(Module module) {
        LoadedModuleMapper mapper = mock(LoadedModuleMapper.class);
        when(mapper.convertToLoadedModule(module)).thenReturn(new LoadedModule());
        QueryModuleLoader loader = new QueryModuleLoader();
        ReflectionTestUtils.setField(loader, "loadedModuleMapper", mapper);
        ReflectionTestUtils.setField(loader, "genericQueryRepository", repository);
        ReflectionTestUtils.setField(loader, "moduleLoaderHelper", helper);
        ReflectionTestUtils.setField(loader, "namedDataSources", sources);
        return loader.load(module, new ModuleLoaderContext(), Map.of(), false);
    }

    @Test
    void aQueryModuleRunsOnTheNamedDatabase() {
        LoadedModule loaded = loadQuery(module("reports"));
        verify(repository).runQuery(eq("SELECT page FROM visits"), anyMap(), eq("reports"));
        assertThat(loaded.getData()).isEqualTo(List.of(Map.of("page", "home")));
    }

    @Test
    void aRealDescriptionRunsOnTheCmsDatabase() {
        loadQuery(module("Top 5 pages this week"));
        verify(repository).runQuery(eq("SELECT page FROM visits"), anyMap(), isNull());
    }

    @Test
    void withNoExtraDatabasesConfiguredItRunsOnTheCmsDatabase() {
        assertThat(QueryModuleLoader.connectionFor(null, module("reports"))).isNull();
    }

    @Test
    void aQueryServiceModuleRunsItsQueryOnTheNamedDatabase() throws Exception {
        Module module = module("reports");
        module.setDataHandler("https://svc.test/stats");
        LoadedModuleMapper mapper = mock(LoadedModuleMapper.class);
        when(mapper.convertToLoadedModule(module)).thenReturn(new LoadedModule());
        when(helper.callModuleService(any(), any(), any(), anyString())).thenReturn("{}");

        QueryServiceModuleLoader loader = new QueryServiceModuleLoader();
        ReflectionTestUtils.setField(loader, "mapper", mapper);
        ReflectionTestUtils.setField(loader, "genericQueryRepository", repository);
        ReflectionTestUtils.setField(loader, "moduleLoaderHelper", helper);
        ReflectionTestUtils.setField(loader, "namedDataSources", sources);
        LoadedModule loaded = loader.load(module, new ModuleLoaderContext(), Map.of(), false);

        verify(repository).runQuery(eq("SELECT page FROM visits"), anyMap(), eq("reports"));
        assertThat(loaded.getError()).isNull();
    }
}
