package org.hashtagcms.admin.controller.errorhandler;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

import static org.assertj.core.api.Assertions.assertThat;

class AdminExceptionHandlerTest {

    private final AdminExceptionHandler handler = new AdminExceptionHandler();

    @Test
    void testHandleMaxUploadSizeExceededWithReferer() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setServerPort(8082);
        request.addHeader("Referer", "http://localhost:8082/hashtag-cms/admin/gallery/create");

        MaxUploadSizeExceededException ex = new MaxUploadSizeExceededException(50 * 1024 * 1024);
        String redirect = handler.handleMaxUploadSizeExceeded(ex, request);

        assertThat(redirect).startsWith("redirect:http://localhost:8082/hashtag-cms/admin/gallery/create?_upload_error=");
    }

    @Test
    void crossSiteRefererIsNotFollowed() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Referer", "https://evil.example/phish");

        String redirect = handler.handleMaxUploadSizeExceeded(new MaxUploadSizeExceededException(1), request);

        assertThat(redirect).startsWith("redirect:/admin/gallery/create?_upload_error=");
    }

    @Test
    void testHandleMaxUploadSizeExceededWithoutReferer() {
        MockHttpServletRequest request = new MockHttpServletRequest();

        MaxUploadSizeExceededException ex = new MaxUploadSizeExceededException(50 * 1024 * 1024);
        String redirect = handler.handleMaxUploadSizeExceeded(ex, request);

        assertThat(redirect).startsWith("redirect:/admin/gallery/create?_upload_error=");
    }
}
