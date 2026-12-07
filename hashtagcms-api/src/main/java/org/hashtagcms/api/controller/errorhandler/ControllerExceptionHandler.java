package org.hashtagcms.api.controller.errorhandler;

import org.hashtagcms.api.dto.ErrorDetail;
import org.hashtagcms.api.dto.ErrorResponse;
import org.hashtagcms.common.web.HashtagApiController;
import org.hashtagcms.support.exceptions.ErrorCode;
import org.hashtagcms.support.exceptions.ResourceNotFoundException;
import org.hashtagcms.core.model.BaseException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.support.DefaultMessageSourceResolvable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Controller advice for exception handling.
 *
 * <p>Scoped to <b>API routes only</b> — controllers in the {@code org.hashtagcms.api}
 * module package or annotated with {@link HashtagApiController} (consumer overrides
 * in their own packages). This keeps the JSON {@link ErrorResponse} envelope off the
 * HTML frontend/admin, whose errors fall through to Spring's default handling (e.g. a
 * missing frontend page yields a proper 404 page instead of a 500 JSON body).</p>
 */
@ControllerAdvice(basePackages = "org.hashtagcms.api", annotations = HashtagApiController.class)
@Slf4j
public final class ControllerExceptionHandler {

    private static final String EXCEPTION = "Exception : ";

    /**
     * Catches all the exceptions from javax.validation.Valid and converts it to ErrorResponse.
     *
     * @param exception
     * @return ResponseEntity<ErrorResponse>
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ErrorResponse> validation(final MethodArgumentNotValidException exception) {
        log.error("Javax validation exception : ", exception);
        // One problem at a time and always the same one, as the PHP API answers: the site first, then lang, platform
        // and category, then any other field by name. (All messages used to be joined, in an order that changed per call.)
        var order = java.util.List.of("site", "lang", "platform", "category");
        var errorMessage = exception.getBindingResult().getFieldErrors().stream()
                .filter(e -> e.getDefaultMessage() != null && !e.getDefaultMessage().isEmpty())
                .sorted(java.util.Comparator
                        .comparingInt((org.springframework.validation.FieldError e) -> {
                            int i = order.indexOf(e.getField());
                            return i < 0 ? order.size() : i;
                        })
                        .thenComparing(org.springframework.validation.FieldError::getField))
                .map(DefaultMessageSourceResolvable::getDefaultMessage)
                .findFirst()
                .orElseGet(() -> exception.getAllErrors().stream().map(DefaultMessageSourceResolvable::getDefaultMessage)
                        .filter(x -> x != null && !x.isEmpty()).sorted().findFirst().orElse("Invalid request."));
        return createResponse(errorMessage, HttpStatus.BAD_REQUEST, ErrorCode.INVALID_REQUEST);
    }

    /**
     * Catches all the exception from HttpMessageNotReadableException.
     *
     * @param exception
     * @return ResponseEntity
     */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ErrorResponse> handleDataBindException(final HttpMessageNotReadableException exception) {
        log.error(EXCEPTION, exception);
        // The parser's own message names internal classes; the caller only needs to know the body was not readable.
        return createResponse("Malformed request body.", HttpStatus.BAD_REQUEST, ErrorCode.INVALID_REQUEST);
    }


    /**
     * Catches all the exceptions from {@link BaseException} and converts it to {@link ErrorResponse}.
     *
     * @param exception {@link BaseException}
     * @return ResponseEntity<ErrorResponse> {@link ResponseEntity}
     */
    @ExceptionHandler(BaseException.class)
    public ResponseEntity<ErrorResponse> handleBaseException(final BaseException exception) {
        log.error(EXCEPTION, exception);
        return createResponse(exception, exception.getCode());
    }

    /** The same for {@link org.hashtagcms.support.exceptions.BaseException}, the base of ResourceNotFoundException and ApiException. */
    @ExceptionHandler(org.hashtagcms.support.exceptions.BaseException.class)
    public ResponseEntity<ErrorResponse> handleSupportBaseException(final org.hashtagcms.support.exceptions.BaseException exception) {
        log.error(EXCEPTION, exception);
        return createResponse(exception, exception.getCode());
    }


    /**
     * A request that matched no API handler and no static resource — return a proper
     * 404 (not the generic 500 the catch-all {@link Exception} handler would give).
     *
     * @param exception {@link NoResourceFoundException}
     * @return ResponseEntity<ErrorResponse> {@link ResponseEntity}
     */
    @ExceptionHandler(NoResourceFoundException.class)
    public ResponseEntity<ErrorResponse> handleNoResourceFound(final NoResourceFoundException exception) {
        return createResponse(exception.getMessage(), HttpStatus.NOT_FOUND, ErrorCode.INVALID_REQUEST);
    }

    /**
     * Catches all the {@link Exception} and converts it to ErrorResponse.
     *
     * @param exception {@link Exception}
     * @return ResponseEntity<ErrorResponse> {@link ResponseEntity}
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleException(final Exception exception) {
        log.error(EXCEPTION, exception);
        ResponseStatus responseStatus = exception.getClass().getAnnotation(ResponseStatus.class);
        if (responseStatus != null && responseStatus.code().is4xxClientError()) {
            return createResponse(exception.getMessage(), responseStatus.code(), ErrorCode.INVALID_REQUEST);
        }
        // An unexpected error's message can name tables, classes or SQL; it goes to the log, not to the caller.
        return createResponse("Internal server error.", HttpStatus.INTERNAL_SERVER_ERROR, ErrorCode.INTERNAL_SERVER_ERROR);
    }


    /**
     * Catches exception from handleResourceNotFoundException.
     *
     * @param exception
     * @return ResponseEntity
     */
    @ExceptionHandler(ResourceNotFoundException.class)
    public ResponseEntity<ErrorResponse> handleResourceNotFoundException(final ResourceNotFoundException exception) {
        // PHP answers 404 for an unknown site or category ("Category not found"); a frontend in api mode shows its
        // theme's 404 page for it. Expected for any mistyped URL, so not logged as an error.
        log.debug("Not found: {}", exception.getMessage());
        return createResponse(exception.getMessage(), HttpStatus.NOT_FOUND, ErrorCode.INVALID_REQUEST);
    }

    /**
     * Catches exception from handleResourceNotFoundException.
     *
     * @param exception
     * @return ResponseEntity
     */
    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<ErrorResponse> handleMissingParamException(final MissingServletRequestParameterException exception) {
        log.error(EXCEPTION, exception);
        return createResponse(exception.getMessage(), HttpStatus.BAD_REQUEST, ErrorCode.INVALID_REQUEST);
    }

    /**
     * method to create error response for exceptions.
     *
     * @param exception
     * @param code
     * @return ResponseEntity
     */
    private ResponseEntity<ErrorResponse> createResponse(final Exception exception, final ErrorCode code) {
        log.error(EXCEPTION, exception);
        ResponseStatus responseStatus = exception.getClass().getAnnotation(ResponseStatus.class);
        return createResponse(exception.getMessage(),
                Optional.ofNullable(responseStatus).map(ResponseStatus::code).orElse(HttpStatus.INTERNAL_SERVER_ERROR),
                code);

    }

    /**
     * method to create response for exception.
     *
     * @param errorMessage
     * @param status
     * @param code
     * @return ResponseEntity
     */
    private ResponseEntity<ErrorResponse> createResponse(final String errorMessage, final HttpStatus status, final ErrorCode code) {
        HttpStatus httpStatus = Optional.ofNullable(status).orElse(HttpStatus.BAD_REQUEST);
        var error = new ErrorDetail(code != null ? code.name() : null, errorMessage);
        var er = new ErrorResponse(errorMessage, httpStatus.value(), List.of(error));
        return new ResponseEntity<>(er, httpStatus);
    }

}