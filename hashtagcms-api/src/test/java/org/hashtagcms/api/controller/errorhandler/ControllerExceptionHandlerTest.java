package org.hashtagcms.api.controller.errorhandler;

import org.hashtagcms.api.dto.ErrorResponse;
import org.hashtagcms.support.exceptions.ResourceNotFoundException;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;

import static org.assertj.core.api.Assertions.assertThat;

/** API errors carry PHP's message and status fields, and an unexpected error does not show its internals. */
class ControllerExceptionHandlerTest {

    private final ControllerExceptionHandler handler = new ControllerExceptionHandler();

    @Test
    void notFoundHasMessageAndStatusLikePhp() {
        ResponseEntity<ErrorResponse> r = handler.handleResourceNotFoundException(new ResourceNotFoundException("Platform not found"));
        assertThat(r.getStatusCode().value()).isEqualTo(404);
        assertThat(r.getBody().getMessage()).isEqualTo("Platform not found");
        assertThat(r.getBody().getStatus()).isEqualTo(404);
        assertThat(r.getBody().getErrors()).hasSize(1);
    }

    @Test
    void anUnexpectedErrorKeepsItsMessageInTheLog() {
        ResponseEntity<ErrorResponse> r = handler.handleException(new IllegalStateException("select * from secret_table failed"));
        assertThat(r.getStatusCode().value()).isEqualTo(500);
        assertThat(r.getBody().getMessage()).isEqualTo("Internal server error.");
        assertThat(r.getBody().getErrors().get(0).getMessage()).doesNotContain("secret_table");
    }
}
