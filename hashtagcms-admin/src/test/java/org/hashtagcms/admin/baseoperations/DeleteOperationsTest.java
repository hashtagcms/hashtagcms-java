package org.hashtagcms.admin.baseoperations;

import org.hashtagcms.admin.baseoperations.dto.ListingInfo;
import org.hashtagcms.admin.service.PermissionService;
import org.hashtagcms.core.eloquent.EloquentWrapper;
import org.hashtagcms.core.eloquent.ReadQueryBuilder;
import org.hashtagcms.core.model.CrudTimeProp;
import org.hashtagcms.core.model.Currency;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.io.Serializable;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DeleteOperationsTest {

    @Mock
    private PermissionService permissionService;

    @Mock
    private EntityManager em;

    @InjectMocks
    private DeleteOperations<Currency, Serializable> deleteOperations;

    @InjectMocks
    private DeleteOperations<SoftDeletableTestEntity, Serializable> softDeleteOperations;

    private ListingInfo<Currency> currencyListingInfo;

    public static class SoftDeletableTestEntity extends CrudTimeProp {
        private Long id;

        public SoftDeletableTestEntity(Long id) {
            this.id = id;
        }

        @Override
        public Long getPrimaryKey() {
            return id;
        }

        @Override
        public boolean enableSoftDelete() {
            return true;
        }
    }

    private <T> ListingInfo<T> createListingInfo(Class<T> clazz, String module, long minResults) {
        return new ListingInfo<>(
                clazz,
                List.of(),
                List.of(),
                List.of(),
                List.of(),
                Map.of(),
                "/admin/" + module,
                minResults,
                List.of(),
                List.of(),
                module,
                null
        );
    }

    @BeforeEach
    void setUp() {
        currencyListingInfo = createListingInfo(Currency.class, "currency", 0L);
    }

    @Test
    void testDeletePermissionDenied() {
        when(permissionService.can(100L, "currency", "delete")).thenReturn(false);

        ResponseEntity<?> response = deleteOperations.delete(currencyListingInfo, 1L, 100L);

        assertEquals(HttpStatus.FORBIDDEN, response.getStatusCode());
        assertEquals(Map.of("id", 1L, "success", false, "message", "Access Denied"), response.getBody());
        verifyNoInteractions(em);
    }

    @Test
    @SuppressWarnings("unchecked")
    void testDeleteMinResultsLimitReached() {
        // Row count now comes from the Eloquent dataSource (read().totalCount()).
        EloquentWrapper<Currency> dataSource = mock(EloquentWrapper.class);
        ReadQueryBuilder<Currency> readQueryBuilder = mock(ReadQueryBuilder.class);
        when(dataSource.read()).thenReturn(readQueryBuilder);
        when(readQueryBuilder.totalCount()).thenReturn(2L);

        ListingInfo<Currency> infoWithMin = new ListingInfo<>(
                Currency.class, List.of(), List.of(), List.of(), List.of(), Map.of(),
                "/admin/currency", 2L, List.of(), List.of(), "currency", dataSource);

        when(permissionService.can(100L, "currency", "delete")).thenReturn(true);

        lenient().when(permissionService.can(eq(100L), eq("currency"), eq("delete"), any())).thenReturn(true);

        ResponseEntity<?> response = deleteOperations.delete(infoWithMin, 1L, 100L);

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        assertTrue(response.getBody().toString().contains("minimum records limit reached (2)"));
        verify(em, never()).remove(any());
        verify(em, never()).merge(any());
    }

    @Test
    void testDeleteEntityNotFound() {
        when(permissionService.can(100L, "currency", "delete")).thenReturn(true);
        lenient().when(permissionService.can(eq(100L), eq("currency"), eq("delete"), any())).thenReturn(true);
        when(em.find(Currency.class, 999L)).thenReturn(null);

        ResponseEntity<?> response = deleteOperations.delete(currencyListingInfo, 999L, 100L);

        assertEquals(HttpStatus.NOT_FOUND, response.getStatusCode());
        assertEquals(Map.of("id", 999L, "success", false, "message", "No entry with id: 999"), response.getBody());
    }

    @Test
    void testHardDeleteWhenSoftDeleteDisabled() {
        Currency currency = Currency.builder().id(10L).name("Yen").isoCode("JPY").build();
        assertFalse(currency.enableSoftDelete(), "Currency has soft-delete disabled");

        when(permissionService.can(100L, "currency", "delete")).thenReturn(true);

        lenient().when(permissionService.can(eq(100L), eq("currency"), eq("delete"), any())).thenReturn(true);
        when(em.find(Currency.class, 10L)).thenReturn(currency);

        ResponseEntity<?> response = deleteOperations.delete(currencyListingInfo, 10L, 100L);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals(Map.of("id", 10L, "success", true), response.getBody());
        verify(em).remove(currency);
        verify(em, never()).merge(any());
    }

    @Test
    void testSoftDeleteWhenSoftDeleteEnabled() {
        SoftDeletableTestEntity entity = new SoftDeletableTestEntity(20L);
        assertTrue(entity.enableSoftDelete());
        assertNull(entity.getDeletedAt());

        ListingInfo<SoftDeletableTestEntity> softDeleteInfo = createListingInfo(SoftDeletableTestEntity.class, "testModule", 0L);

        when(permissionService.can(100L, "testModule", "delete")).thenReturn(true);

        lenient().when(permissionService.can(eq(100L), eq("testModule"), eq("delete"), any())).thenReturn(true);
        when(em.find(SoftDeletableTestEntity.class, 20L)).thenReturn(entity);

        ResponseEntity<?> response = softDeleteOperations.delete(softDeleteInfo, 20L, 100L);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals(Map.of("id", 20L, "success", true), response.getBody());
        assertNotNull(entity.getDeletedAt(), "deletedAt timestamp must be set");
        verify(em).merge(entity);
        verify(em, never()).remove(any());
    }
}
