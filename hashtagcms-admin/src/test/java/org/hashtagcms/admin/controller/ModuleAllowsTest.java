package org.hashtagcms.admin.controller;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** PHP HasCrudOperations::moduleAllows: delete/publish run only on modules that offer them. */
class ModuleAllowsTest {

    private BaseController<?, ?> controller(List<Object> dataFields, List<String> actionFields) {
        BaseController<?, ?> c = new CountryController(org.mockito.Mockito.mock(org.hashtagcms.admin.cmsmodel.CountryWrapper.class));
        ReflectionTestUtils.setField(c, "dataFields", new ArrayList<>(dataFields));
        c.setActionFields(actionFields);
        return c;
    }

    @Test
    void deleteNeedsTheDeleteAction() {
        assertThat(controller(List.of("id"), List.of("edit")).moduleAllows("delete")).isFalse();
        assertThat(controller(List.of("id"), List.of("edit", "delete")).moduleAllows("delete")).isTrue();
        assertThat(controller(List.of(), null).moduleAllows("delete")).isTrue();
    }

    /** PHP CmslogController declares {@code $actionFields = []}: nothing can be deleted or published by URL. */
    @Test
    void declaredEmptyActionFieldsOfferNothing() {
        assertThat(controller(List.of("id"), List.of()).moduleAllows("delete")).isFalse();
        assertThat(controller(List.of(), List.of()).moduleAllows("delete")).isFalse();
        assertThat(controller(List.of(), List.of()).moduleAllows("publish")).isFalse();
    }

    @Test
    void undeclaredActionFieldsOfferEverything() {
        assertThat(controller(List.of("id"), null).moduleAllows("delete")).isTrue();
        assertThat(controller(List.of(), null).moduleAllows("publish")).isTrue();
        assertThat(controller(List.of("id"), null).moduleAllows("publish")).isFalse();
    }

    @Test
    void cmsLogCannotBeDeletedFrom() {
        BaseController<?, ?> log = new CmslogController(org.mockito.Mockito.mock(org.hashtagcms.admin.cmsmodel.CmsLogWrapper.class));
        log.configure();
        assertThat(log.moduleAllows("delete")).isFalse();
        assertThat(log.moduleAllows("publish")).isFalse();
    }

    @Test
    void publishNeedsPublishStatusOrThePublishAction() {
        assertThat(controller(List.of("id", "publish_status"), List.of("edit")).moduleAllows("publish")).isTrue();
        assertThat(controller(List.of("id"), List.of("edit", "publish")).moduleAllows("publish")).isTrue();
        assertThat(controller(List.of("id"), List.of("edit", "delete")).moduleAllows("publish")).isFalse();
        assertThat(controller(List.of("id"), List.of()).moduleAllows("publish")).isFalse();
    }
}
