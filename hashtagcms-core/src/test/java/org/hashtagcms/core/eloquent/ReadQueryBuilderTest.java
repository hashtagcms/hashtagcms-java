package org.hashtagcms.core.eloquent;

import org.hashtagcms.core.eloquent.scope.LangScope;
import org.hashtagcms.core.eloquent.scope.SiteScope;
import org.hashtagcms.core.model.Category;
import org.hashtagcms.core.model.CategoryLang;
import org.hashtagcms.core.model.Platform;
import org.hashtagcms.core.model.Site;
import org.hashtagcms.core.repo.GenericQueryRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

/**
 * SQL produced by {@link ReadQueryBuilder}: values are always bound parameters, identifiers
 * are validated, global scopes can be switched off, plus aggregates and has/doesntHave.
 */
class ReadQueryBuilderTest {

    private GenericQueryRepository repo;
    private CategoryWrapper categories;
    private LangWrapper langs;

    static class LangWrapper extends EloquentWrapper<CategoryLang> {
        LangWrapper() {
            super(CategoryLang.class);
            addGlobalScope("lang", new LangScope<>());
        }
    }

    static class SiteWrapper extends EloquentWrapper<Site> {
        SiteWrapper() {
            super(Site.class);
        }
    }

    static class PlatformWrapper extends EloquentWrapper<Platform> {
        PlatformWrapper() {
            super(Platform.class);
        }
    }

    static class CategoryWrapper extends EloquentWrapper<Category> {
        CategoryWrapper(LangWrapper lang, SiteWrapper site, PlatformWrapper platform) {
            super(Category.class);
            enableSiteScope();
            hasOne("lang", lang);
            hasMany("langs", lang, RelationConfig::disableGlobalScope);
            belongsTo("site", site);
            belongsToMany("platforms", platform);
            enableSoftDelete();
        }
    }

    @BeforeEach
    void setUp() {
        repo = mock(GenericQueryRepository.class);
        when(repo.runQuery(anyString(), anyMap())).thenReturn(new ArrayList<>());
        langs = new LangWrapper();
        SiteWrapper sites = new SiteWrapper();
        PlatformWrapper platforms = new PlatformWrapper();
        categories = new CategoryWrapper(langs, sites, platforms);
        for (EloquentWrapper<?> w : List.of(langs, sites, platforms, categories)) {
            w.setGenericQueryRepository(repo);
        }
    }

    @AfterEach
    void tearDown() {
        RequestContextHolder.resetRequestAttributes();
    }

    private record Captured(String sql, Map<String, Object> params) { }

    @SuppressWarnings("unchecked")
    private Captured lastQuery() {
        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<Map<String, Object>> params = ArgumentCaptor.forClass(Map.class);
        verify(repo, atLeastOnce()).runQuery(sql.capture(), params.capture());
        return new Captured(sql.getValue(), params.getValue());
    }

    private static void inAdminSession(long siteId) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.getSession(true).setAttribute(SiteScope.SESSION_ATTRIBUTE, siteId);
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
    }

    // Bound values and identifiers ----------------------------------------------------

    @Test
    void valuesAreBoundNeverConcatenated() {
        String hostile = "x' OR '1'='1";
        categories.read().where("link_rewrite", Operator.EQUALS, hostile).get();

        Captured q = lastQuery();
        assertFalse(q.sql().contains(hostile), q.sql());
        assertTrue(q.sql().contains("link_rewrite = :p"), q.sql());
        assertTrue(q.params().containsValue(hostile));
    }

    @Test
    void invalidColumnNamesAreRejected() {
        ReadQueryBuilder<Category> b = categories.read();
        assertThrows(IllegalArgumentException.class,
                () -> b.where("id = 1 OR 1", Operator.EQUALS, 1).get());
        assertThrows(IllegalArgumentException.class, () -> categories.read().orderBy("id; DROP TABLE x"));
        assertThrows(IllegalArgumentException.class,
                () -> categories.read().select(List.of("id, (SELECT 1)")).get());
    }

    @Test
    void unknownRelationInWhereIsRejected() {
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> categories.read().where("nope.name", Operator.EQUALS, "a").get());
        assertTrue(ex.getMessage().contains("nope"));
    }

    @Test
    void unknownRelationInWithListsDefinedRelations() {
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> categories.read().with(List.of("nope")).get());
        assertTrue(ex.getMessage().contains("lang"), ex.getMessage());
    }

    @Test
    void inListBindsEachValueAndEmptyListMatchesNothing() {
        categories.read().withoutGlobalScopes().whereIn("id", List.of(1L, 2L, 3L)).get();
        Captured q = lastQuery();
        assertTrue(q.sql().contains("id IN (:p0, :p1, :p2)"), q.sql());
        assertEquals(List.of(1L, 2L, 3L), new ArrayList<>(q.params().values()));

        categories.read().withoutGlobalScopes().whereIn("id", List.of()).get();
        assertTrue(lastQuery().sql().contains("1=0"));
    }

    @Test
    void selectKeepsAliases() {
        categories.read().withoutGlobalScopes().select(List.of("id", "link_rewrite as slug")).get();
        assertTrue(lastQuery().sql().startsWith("SELECT id,link_rewrite AS slug FROM categories"), lastQuery().sql());
    }

    // Global scopes ----------------------------------------------------------------------

    @Test
    void siteScopeUsesTheAdminSessionSite() {
        inAdminSession(7L);
        categories.read().get();
        Captured q = lastQuery();
        assertTrue(q.sql().contains("site_id = :p"), q.sql());
        assertTrue(q.params().containsValue(7L));
        assertTrue(q.sql().contains("deleted_at IS NULL"), q.sql());
    }

    @Test
    void siteScopeFallsBackToDefaultSiteWithoutASession() {
        categories.read().get();
        assertTrue(lastQuery().params().containsValue(1L));
    }

    @Test
    void scopesCanBeSwitchedOff() {
        categories.read().withoutGlobalScope("site").get();
        Captured q = lastQuery();
        assertFalse(q.sql().contains("site_id"), q.sql());
        assertTrue(q.sql().contains("deleted_at IS NULL"), q.sql());

        categories.read().withoutGlobalScopes().get();
        assertFalse(lastQuery().sql().contains("WHERE"), lastQuery().sql());
    }

    @Test
    void scopesStayAndedWhenTheQueryUsesOrWhere() {
        categories.read().withoutGlobalScope("site")
                .where("id", Operator.EQUALS, 1).orWhere("id", Operator.EQUALS, 2).get();
        String sql = lastQuery().sql();
        assertTrue(sql.contains("WHERE deleted_at IS NULL AND (((id = :p0) OR (id = :p1)))")
                || sql.contains("WHERE deleted_at IS NULL AND ((id = :p0) OR (id = :p1))"), sql);
    }

    @Test
    void scopesAreNotAppliedTwiceAcrossGetAndCount() {
        ReadQueryBuilder<Category> b = categories.read().withoutGlobalScope("site");
        b.get();
        b.count();
        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        verify(repo).runCountQuery(sql.capture(), anyMap());
        assertEquals(1, sql.getValue().split("deleted_at IS NULL", -1).length - 1, sql.getValue());
    }

    @Test
    void relationWithDisabledScopesLoadsAllLanguages() {
        List<Map<String, Object>> rows = new ArrayList<>(List.of(new HashMap<>(Map.of("id", 5L))));
        when(repo.runQuery(startsWith("SELECT * FROM categories"), anyMap())).thenReturn(rows);

        categories.read().withoutGlobalScopes().with(List.of("langs")).get();

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        verify(repo, atLeastOnce()).runQuery(sql.capture(), anyMap());
        String langQuery = sql.getAllValues().stream().filter(s -> s.contains("category_langs")).findFirst().orElseThrow();
        assertFalse(langQuery.contains("lang_id ="), langQuery);
    }

    @Test
    void relationConstraintIsApplied() {
        LangWrapper lang = new LangWrapper();
        lang.setGenericQueryRepository(repo);
        EloquentWrapper<Category> wrapper = new EloquentWrapper<>(Category.class) {
            {
                hasMany("published", lang, conf -> conf.constrain(q -> q.where("name", Operator.NOT_EQUALS, "draft")));
            }
        };
        wrapper.setGenericQueryRepository(repo);
        when(repo.runQuery(startsWith("SELECT * FROM categories"), anyMap()))
                .thenReturn(new ArrayList<>(List.of(new HashMap<>(Map.of("id", 5L)))));

        wrapper.read().with(List.of("published")).get();

        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        verify(repo, atLeastOnce()).runQuery(sql.capture(), anyMap());
        assertTrue(sql.getAllValues().stream().anyMatch(s -> s.contains("category_langs") && s.contains("name <> :p")),
                sql.getAllValues().toString());
    }

    // Relation conditions --------------------------------------------------------------

    @Test
    void whereOnARelationUsesASubqueryWithTheRelatedScopes() {
        categories.read().withoutGlobalScopes().whereHas("lang", "name", Operator.LIKE, "%news%").get();
        String sql = lastQuery().sql();
        assertTrue(sql.contains("id IN (SELECT category_id FROM category_langs WHERE name LIKE :p0 AND lang_id = :p1)"), sql);
    }

    @Test
    void hasAndDoesntHaveUseExists() {
        categories.read().withoutGlobalScopes().has("site").get();
        String sql = lastQuery().sql();
        assertTrue(sql.contains("EXISTS (SELECT 1 FROM sites has_rel WHERE has_rel.id = categories.site_id)"), sql);

        categories.read().withoutGlobalScopes().doesntHave("langs").get();
        sql = lastQuery().sql();
        assertTrue(sql.contains("NOT EXISTS (SELECT 1 FROM category_langs has_rel WHERE has_rel.category_id = categories.id)"), sql);
    }

    @Test
    void hasOnBelongsToManyJoinsThePivot() {
        categories.read().withoutGlobalScopes().has("platforms").get();
        String sql = lastQuery().sql();
        assertTrue(sql.contains("EXISTS (SELECT 1 FROM category_platform has_pivot JOIN platforms has_rel"), sql);
    }

    @Test
    void hasOnUnknownRelationIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> categories.read().has("nope").get());
    }

    // Aggregates ----------------------------------------------------------------------

    @Test
    void countBindsParameters() {
        when(repo.runCountQuery(anyString(), anyMap())).thenReturn(4L);
        long n = categories.read().withoutGlobalScopes().where("parent_id", Operator.EQUALS, 3L).count();
        assertEquals(4L, n);
        verify(repo).runCountQuery(eq("SELECT COUNT(*) FROM categories WHERE parent_id = :p0"), eq(Map.of("p0", 3L)));
    }

    @Test
    void aggregatesReadTheAggregateColumn() {
        when(repo.runQuery(startsWith("SELECT MAX(read_count)"), anyMap()))
                .thenReturn(List.of(Map.of("aggregate", 42L)));
        assertEquals(42L, categories.read().withoutGlobalScopes().max("read_count"));

        when(repo.runQuery(startsWith("SELECT SUM(read_count)"), anyMap()))
                .thenReturn(List.of(new HashMap<>(Collections.singletonMap("aggregate", null))));
        assertEquals(0, categories.read().withoutGlobalScopes().sum("read_count").intValue());

        when(repo.runQuery(startsWith("SELECT AVG(read_count)"), anyMap()))
                .thenReturn(List.of(new HashMap<>(Collections.singletonMap("aggregate", null))));
        assertNull(categories.read().withoutGlobalScopes().avg("read_count"));

        assertThrows(IllegalArgumentException.class, () -> categories.read().min("read_count) FROM users --"));
    }

    @Test
    void existsChecksForAnyRow() {
        when(repo.runQuery(startsWith("SELECT 1 FROM categories"), anyMap())).thenReturn(List.of(Map.of("1", 1)));
        assertTrue(categories.read().withoutGlobalScopes().exists());
        assertFalse(categories.read().withoutGlobalScopes().doesntExist());
    }

    // Composite keys -----------------------------------------------------------------

    @Test
    void compositeKeyColumnsComeFromTheEmbeddedId() {
        assertEquals(List.of("category_id", "lang_id"), langs.getPrimaryKeys());
        assertTrue(langs.hasCompositeKey());
        assertEquals(List.of("id"), categories.getPrimaryKeys());
    }

    @Test
    void whereKeyHandlesSingleAndCompositeKeys() {
        categories.read().withoutGlobalScopes().whereKey(9L).get();
        assertTrue(lastQuery().sql().endsWith("WHERE id = :p0"), lastQuery().sql());

        langs.read().withoutGlobalScopes().whereKey(new CategoryLang.CategoryLangId(9L, 2L)).get();
        Captured q = lastQuery();
        assertTrue(q.sql().endsWith("WHERE category_id = :p0 AND lang_id = :p1"), q.sql());
        assertEquals(Map.of("p0", 9L, "p1", 2L), q.params());

        langs.read().withoutGlobalScopes().whereKey(Map.of("categoryId", 9L, "lang_id", 2L)).get();
        assertEquals(Map.of("p0", 9L, "p1", 2L), lastQuery().params());

        assertThrows(IllegalArgumentException.class,
                () -> langs.read().whereKey(Map.of("category_id", 9L)));
    }

    private static String startsWith(String prefix) {
        return argThat(s -> s != null && s.startsWith(prefix));
    }

    static class SecretSiteWrapper extends EloquentWrapper<Site> {
        SecretSiteWrapper() {
            super(Site.class);
            hidden("password", "Remember_Token");
        }
    }

    @Test
    void hiddenColumnsAreNeverReturned() {
        SecretSiteWrapper w = new SecretSiteWrapper();
        w.setGenericQueryRepository(repo);
        Map<String, Object> row = new HashMap<>();
        row.put("id", 1);
        row.put("name", "a");
        row.put("password", "$2y$12$hash");
        row.put("remember_token", "tok");
        when(repo.runQuery(anyString(), anyMap())).thenReturn(new ArrayList<>(List.of(row)));

        List<Map<String, Object>> rows = w.read().get();

        assertEquals(Set.of("id", "name"), rows.get(0).keySet());
        assertTrue(w.isHidden("PASSWORD"));
        assertFalse(w.isHidden("name"));
    }
}
