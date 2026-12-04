package org.hashtagcms.core.eloquent;

import org.hashtagcms.core.model.Platform;
import org.hashtagcms.core.model.Site;
import org.hashtagcms.core.repo.GenericQueryRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PatchingUtilityPivotTest {

    @Mock
    private GenericQueryRepository genericQueryRepository;

    static class SiteWrapper extends EloquentWrapper<Site> {
        public SiteWrapper() {
            super(Site.class);
        }

        public void configure(PlatformWrapper platformWrapper) {
            belongsToMany("platforms", platformWrapper, conf -> {
                conf.withPivot("is_default");
            });
        }
    }

    static class PlatformWrapper extends EloquentWrapper<Platform> {
        public PlatformWrapper() {
            super(Platform.class);
        }
    }

    @Test
    @SuppressWarnings("unchecked")
    void testPatchPivotRelationAttachesPivotData() {
        SiteWrapper siteWrapper = new SiteWrapper();
        PlatformWrapper platformWrapper = new PlatformWrapper();

        siteWrapper.setGenericQueryRepository(genericQueryRepository);
        platformWrapper.setGenericQueryRepository(genericQueryRepository);

        siteWrapper.configure(platformWrapper);
        RelationConfig<?> config = siteWrapper.relations.get("platforms");

        // Mock join table query: runQuery is called by patchPivotRelation
        List<Map<String, Object>> pivotRows = List.of(
                new HashMap<>(Map.of("site_id", 1L, "platform_id", 10L, "is_default", 1))
        );
        when(genericQueryRepository.runQuery(contains("platform_site"), anyMap())).thenReturn(pivotRows);

        // Mock related entities query: runQuery is called by platformWrapper.read()...get()
        List<Map<String, Object>> relatedEntities = List.of(
                new HashMap<>(Map.of("id", 10L, "name", "Web", "slug", "web"))
        );
        when(genericQueryRepository.runQuery(contains("platforms"), anyMap())).thenReturn(relatedEntities);

        List<Map<String, Object>> parentData = new ArrayList<>(List.of(
                new HashMap<>(Map.of("id", 1L, "name", "Main Site"))
        ));

        PatchingUtility.patch("platforms", List.of("*"), config, parentData);

        assertTrue(parentData.get(0).containsKey("platforms"));
        Object attachedObj = parentData.get(0).get("platforms");
        assertTrue(attachedObj instanceof List);

        List<Map<String, Object>> attachedList = (List<Map<String, Object>>) attachedObj;
        assertEquals(1, attachedList.size());

        Map<String, Object> platformRecord = attachedList.get(0);
        assertEquals(10L, platformRecord.get("id"));
        assertEquals("Web", platformRecord.get("name"));

        // Check pivot map attachment
        assertTrue(platformRecord.containsKey("pivot"));
        Map<String, Object> pivotMap = (Map<String, Object>) platformRecord.get("pivot");
        assertEquals(1, pivotMap.get("is_default"));
    }
}
