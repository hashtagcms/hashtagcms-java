package org.hashtagcms.admin.controller;

import org.hashtagcms.admin.config.AdminProperties;
import org.hashtagcms.admin.service.ViewRenderer;
import org.hashtagcms.core.repo.jparepos.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ui.ConcurrentModel;
import org.springframework.ui.Model;

import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DashboardControllerTest {

    @Mock
    private ContactRepository contactRepository;

    @Mock
    private SubscriberRepository subscriberRepository;

    @Mock
    private CommentRepository commentRepository;

    @Mock
    private CategoryRepository categoryRepository;

    @Mock
    private PageRepository pageRepository;

    @Mock
    private ViewRenderer viewRenderer;

    private DashboardController dashboardController;

    @BeforeEach
    void setUp() {
        when(viewRenderer.view(anyString())).thenReturn("views/be/modern/dashboard/index");
        dashboardController = new DashboardController(
                contactRepository,
                subscriberRepository,
                commentRepository,
                categoryRepository,
                pageRepository,
                viewRenderer,
                new AdminProperties()
        );
    }


    @Test
    void testIndexWithZeroCounts() {
        when(viewRenderer.getActiveAdminSiteId()).thenReturn(1L);
        when(contactRepository.countTodayBySiteId(eq(1L), any(Date.class))).thenReturn(0L);
        when(subscriberRepository.countTodayBySiteId(eq(1L), any(Date.class))).thenReturn(0L);
        when(commentRepository.countTodayBySiteId(eq(1L), any(Date.class))).thenReturn(0L);

        when(contactRepository.countBySiteIdAndDeletedAtIsNull(1L)).thenReturn(0L);
        when(subscriberRepository.countBySiteIdAndDeletedAtIsNull(1L)).thenReturn(0L);
        when(commentRepository.countBySiteIdAndDeletedAtIsNull(1L)).thenReturn(0L);

        when(categoryRepository.findTopCategoriesByReadCount(10)).thenReturn(List.of(
                Map.of("read_count", 5, "link_rewrite", "home")
        ));
        when(pageRepository.findTopPagesByReadCount(10)).thenReturn(List.of(
                Map.of("read_count", 10, "link_rewrite", "about")
        ));

        when(viewRenderer.render(eq("views/be/modern/dashboard/index"), anyMap(), any(Model.class)))
                .thenReturn("views/be/modern/dashboard/index");

        Model model = new ConcurrentModel();
        String view = dashboardController.index(model);

        assertThat(view).isEqualTo("views/be/modern/dashboard/index");

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, Object>> dataCaptor = ArgumentCaptor.forClass(Map.class);
        verify(viewRenderer).render(eq("views/be/modern/dashboard/index"), dataCaptor.capture(), eq(model));

        Map<String, Object> data = dataCaptor.getValue();
        assertThat(data.get("moduleName")).isEqualTo("Dashboard");

        @SuppressWarnings("unchecked")
        List<Map<String, Object>> cards = (List<Map<String, Object>>) data.get("data");
        assertThat(cards).hasSize(3);

        assertThat(cards.get(0).get("label")).isEqualTo("Contacts");
        assertThat(cards.get(0).get("total")).isEqualTo(0L);
        assertThat(cards.get(0).get("icon")).isEqualTo("fa fa-telegram");
        assertThat(cards.get(0).get("link")).isEqualTo("contact");

        assertThat(cards.get(1).get("label")).isEqualTo("Subscribers");
        assertThat(cards.get(1).get("total")).isEqualTo(0L);
        assertThat(cards.get(1).get("icon")).isEqualTo("fa fa-handshake-o");
        assertThat(cards.get(1).get("link")).isEqualTo("subscriber");

        assertThat(cards.get(2).get("label")).isEqualTo("Comments");
        assertThat(cards.get(2).get("total")).isEqualTo(0L);
        assertThat(cards.get(2).get("icon")).isEqualTo("fa fa-comments-o");
        assertThat(cards.get(2).get("link")).isEqualTo("comment");

        @SuppressWarnings("unchecked")
        Map<String, Object> graphData = (Map<String, Object>) data.get("graphData");
        assertThat(graphData).containsKey("categories");
        assertThat(graphData).containsKey("pages");
    }

    @Test
    void testIndexWithNewTodayCounts() {
        when(viewRenderer.getActiveAdminSiteId()).thenReturn(1L);
        when(contactRepository.countTodayBySiteId(eq(1L), any(Date.class))).thenReturn(3L);
        when(subscriberRepository.countTodayBySiteId(eq(1L), any(Date.class))).thenReturn(5L);
        when(commentRepository.countTodayBySiteId(eq(1L), any(Date.class))).thenReturn(2L);

        when(contactRepository.countBySiteIdAndDeletedAtIsNull(1L)).thenReturn(10L);
        when(subscriberRepository.countBySiteIdAndDeletedAtIsNull(1L)).thenReturn(25L);
        when(commentRepository.countBySiteIdAndDeletedAtIsNull(1L)).thenReturn(12L);

        when(categoryRepository.findTopCategoriesByReadCount(10)).thenReturn(Collections.emptyList());
        when(pageRepository.findTopPagesByReadCount(10)).thenReturn(Collections.emptyList());

        when(viewRenderer.render(eq("views/be/modern/dashboard/index"), anyMap(), any(Model.class)))
                .thenReturn("views/be/modern/dashboard/index");

        Model model = new ConcurrentModel();
        dashboardController.index(model);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Map<String, Object>> dataCaptor = ArgumentCaptor.forClass(Map.class);
        verify(viewRenderer).render(eq("views/be/modern/dashboard/index"), dataCaptor.capture(), eq(model));

        Map<String, Object> data = dataCaptor.getValue();
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> cards = (List<Map<String, Object>>) data.get("data");

        assertThat(cards.get(0).get("label")).isEqualTo("Contacts ( 3 <span class='new'>new</span> )");
        assertThat(cards.get(0).get("total")).isEqualTo(10L);

        assertThat(cards.get(1).get("label")).isEqualTo("Subscribers ( 5 <span class='new'>new</span> )");
        assertThat(cards.get(1).get("total")).isEqualTo(25L);

        assertThat(cards.get(2).get("label")).isEqualTo("Comments ( 2 <span class='new'>new</span> )");
        assertThat(cards.get(2).get("total")).isEqualTo(12L);
    }
}
