package org.hashtagcms.admin.baseoperations;

import org.hashtagcms.admin.baseoperations.dto.ListingInfo;
import org.hashtagcms.admin.config.AdminUiConfig;
import org.hashtagcms.core.eloquent.EloquentWrapper;
import org.hashtagcms.core.eloquent.Operator;
import org.hashtagcms.core.eloquent.ReadQueryBuilder;
import org.hashtagcms.core.model.Category;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

/** Admin search (PHP AdminBaseModel::searchData parity): field names are validated, values go to the builder as values. */
class ListingOperationsSearchTest {

    private ListingOperations<Category, Long> ops;
    private ReadQueryBuilder<Category> builder;
    private ListingInfo<Category> info;
    private EloquentWrapper<Category> wrapper;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        ops = new ListingOperations<>();
        AdminUiConfig ui = mock(AdminUiConfig.class);
        when(ui.getLimit()).thenReturn(20L);
        ReflectionTestUtils.setField(ops, "uiConfig", ui);

        builder = mock(ReadQueryBuilder.class, RETURNS_SELF);
        when(builder.get()).thenReturn(List.of());
        wrapper = mock(EloquentWrapper.class);
        when(wrapper.read()).thenReturn(builder);
        when(wrapper.getPrimaryKeys()).thenReturn(List.of("id"));
        info = new ListingInfo<>(Category.class, List.of("name", "lang.name", "roles.name as role", "secret"), List.of(), List.of(), List.of(), Map.of(),
                "/admin/category", 0L, List.of(), List.of(), "category", wrapper);
    }

    private void search(String f, String o, String q) {
        try {
            ops.searchV3(info, Map.of("f", f, "o", o, "q", q), 1L);
        } catch (NullPointerException ignored) {
            // response building needs more collaborators; the query part has already run
        }
    }

    @Test
    void injectedFieldNamesAreRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> ops.searchV3(info, Map.of("f", "id = 1 OR 1", "o", "=", "q", "1"), 1L));
        assertThrows(IllegalArgumentException.class,
                () -> ops.searchV3(info, Map.of("f", "lang.name;", "o", "=", "q", "1"), 1L));
    }

    @Test
    void valueIsPassedAsAValue() {
        search("lang.name", "%like%", "x' OR '1'='1");
        verify(builder).where("lang.name", Operator.LIKE, "%x' OR '1'='1%");
    }

    @Test
    void phpOperatorsAreAccepted() {
        search("id", "<>", "3");
        verify(builder).where("id", Operator.NOT_EQUALS, "3");
        search("name", "not like", "a%");
        verify(builder).where("name", Operator.NOT_LIKE, "a%");
    }

    @Test
    void onlyListedColumnsCanBeSearched() {
        assertThrows(IllegalArgumentException.class,
                () -> ops.searchV3(info, Map.of("f", "password", "o", "like%", "q", "$2y$"), 1L));
        search("id", "=", "1"); // primary key: the search bar's default field
        verify(builder).where("id", Operator.EQUALS, "1");
    }

    @Test
    void aliasMapsToItsColumn() {
        search("role", "=", "editor");
        verify(builder).where("roles.name", Operator.EQUALS, "editor");
    }

    @Test
    void hiddenColumnsCannotBeSearchedEvenWhenListed() {
        when(wrapper.isHidden("secret")).thenReturn(true);
        assertThrows(IllegalArgumentException.class,
                () -> ops.searchV3(info, Map.of("f", "secret", "o", "like%", "q", "a"), 1L));
    }
}
