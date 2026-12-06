package org.hashtagcms.admin.baseoperations;

import org.hashtagcms.admin.baseoperations.dto.ListingInfo;
import org.hashtagcms.admin.config.AdminUiConfig;
import org.hashtagcms.admin.service.PermissionService;
import org.hashtagcms.core.model.Category;
import org.hashtagcms.core.model.Currency;
import org.hashtagcms.core.repo.GenericUpdateRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.any;

@ExtendWith(MockitoExtension.class)
class AddEditOperationsTest {

    @Mock
    private AdminUiConfig uiConfig;

    @Mock
    private GenericUpdateRepository<Object, Long> genericUpdateRepository;

    @Mock
    private PermissionService permissionService;

    @Mock
    private ListingOperations<Object, Long> listingOperations;

    @Mock
    private EntityManager em;

    @InjectMocks
    private AddEditOperations<Object, Long> addEditOperations;

    private ListingInfo<Currency> currencyListingInfo;

    private <T> ListingInfo<T> createListingInfo(Class<T> clazz, String module) {
        return new ListingInfo<>(
                clazz,
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                Map.of(),
                "/admin/" + module,
                0L,
                List.of(),
                List.of(),
                module,
                null
        );
    }

    @BeforeEach
    void setUp() {
        currencyListingInfo = createListingInfo(Currency.class, "currency");
    }

    @Test
    void testCreateFormResponseForAdd() {
        Map<String, java.util.function.Supplier<Object>> bindData = Map.of(
                "extraKey", () -> "extraValue"
        );

        @SuppressWarnings("unchecked")
        ListingInfo<Object> info = (ListingInfo<Object>) (ListingInfo<?>) currencyListingInfo;
        Map<String, Object> result = addEditOperations.createFormResponse(info, null, bindData);

        assertEquals("add", result.get("actionPerformed"));
        assertEquals("Currency", result.get("moduleName"));
        assertEquals("/admin/currency", result.get("backURL"));
        assertEquals("extraValue", result.get("extraKey"));
        assertNull(result.get("data"));
    }

    @Test
    void testCreateFormResponseForEdit() {
        Currency currency = Currency.builder().id(10L).name("US Dollar").isoCode("USD").build();
        when(em.find(Currency.class, 10L)).thenReturn(currency);

        @SuppressWarnings("unchecked")
        ListingInfo<Object> info = (ListingInfo<Object>) (ListingInfo<?>) currencyListingInfo;
        Map<String, Object> result = addEditOperations.createFormResponse(info, 10L, null);

        assertEquals("edit", result.get("actionPerformed"));
        assertEquals(10L, result.get("id"));
        assertEquals(currency, result.get("data"));
        assertEquals("Currency", result.get("moduleName"));
    }

    @Test
    void testCreateEditJsonResponse() {
        Currency currency = Currency.builder().id(10L).name("Euro").isoCode("EUR").build();
        when(em.find(Currency.class, 10L)).thenReturn(currency);

        Map<String, java.util.function.Supplier<Object>> bindData = Map.of("countries", () -> java.util.List.of("DE", "FR"));
        @SuppressWarnings("unchecked")
        ListingInfo<Object> info = (ListingInfo<Object>) (ListingInfo<?>) currencyListingInfo;
        Map<String, Object> result = addEditOperations.createEditJsonResponse(info, 10L, bindData);

        assertEquals(currency, result.get("currency"));
        assertEquals(currency, result.get("data"));
        assertNotNull(result.get("countries"));
    }

    @Test
    void testPublishPermissionDenied() {
        when(permissionService.can(100L, "currency", "publish")).thenReturn(false);

        @SuppressWarnings("unchecked")
        ListingInfo<Object> info = (ListingInfo<Object>) (ListingInfo<?>) currencyListingInfo;
        ResponseEntity<Object> response = addEditOperations.publish(info, 10L, Optional.of((byte) 1), 1L, 100L);

        assertEquals(HttpStatus.FORBIDDEN, response.getStatusCode());
        verifyNoInteractions(em);
    }

    @Test
    void testPublishEntityNotFound() {
        when(permissionService.can(100L, "currency", "publish")).thenReturn(true);
        lenient().when(permissionService.can(eq(100L), eq("currency"), eq("publish"), any())).thenReturn(true);
        when(em.find(Currency.class, 999L)).thenReturn(null);

        @SuppressWarnings("unchecked")
        ListingInfo<Object> info = (ListingInfo<Object>) (ListingInfo<?>) currencyListingInfo;
        ResponseEntity<Object> response = addEditOperations.publish(info, 999L, Optional.of((byte) 1), 1L, 100L);

        assertEquals(HttpStatus.NOT_FOUND, response.getStatusCode());
    }

    @Test
    void testPublishSuccessWithPublishStatusField() {
        Category category = new Category();
        category.setId(10L);
        category.setPublishStatus((byte) 0);

        ListingInfo<Category> categoryInfo = createListingInfo(Category.class, "category");
        when(permissionService.can(100L, "category", "publish")).thenReturn(true);
        lenient().when(permissionService.can(eq(100L), eq("category"), eq("publish"), any())).thenReturn(true);
        when(em.find(Category.class, 10L)).thenReturn(category);
        @SuppressWarnings("unchecked")
        ListingInfo<Object> objInfo = (ListingInfo<Object>) (ListingInfo<?>) categoryInfo;

        ResponseEntity<Object> response = addEditOperations.publish(objInfo, 10L, Optional.of((byte) 0), 2L, 100L);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals((byte) 1, category.getPublishStatus());
        assertEquals(Map.of("id", 10L, "status", (byte) 1), response.getBody());
        verify(genericUpdateRepository).saveEntity(category);
    }

    @Test
    void testPublishGracefulWhenNoPublishStatusField() {
        Currency currency = Currency.builder().id(10L).name("US Dollar").isoCode("USD").build();
        when(permissionService.can(100L, "currency", "publish")).thenReturn(true);
        lenient().when(permissionService.can(eq(100L), eq("currency"), eq("publish"), any())).thenReturn(true);
        when(em.find(Currency.class, 10L)).thenReturn(currency);
        @SuppressWarnings("unchecked")
        ListingInfo<Object> objInfo = (ListingInfo<Object>) (ListingInfo<?>) currencyListingInfo;

        ResponseEntity<Object> response = addEditOperations.publish(objInfo, 10L, Optional.of((byte) 0), 1L, 100L);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals(Map.of("id", 10L, "status", (byte) 1), response.getBody());
        // saveEntity should NOT be invoked since Currency has no publishStatus field
        verify(genericUpdateRepository, never()).saveEntity(any());
    }
}
