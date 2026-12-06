package org.hashtagcms.api.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * The API's error body. {@code message} and {@code status} are the PHP edition's fields, so a client (such as a
 * frontend in api mode) reads an error the same way from either edition; {@code errors} keeps the detail list.
 */
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class ErrorResponse {

    private String message;

    private int status;

    private List<ErrorDetail> errors;
}
