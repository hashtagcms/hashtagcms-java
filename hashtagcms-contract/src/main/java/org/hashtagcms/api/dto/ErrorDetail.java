package org.hashtagcms.api.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class ErrorDetail {

    /**
     * The error code that identifies the type of error that occurred, for programmatic error handling: the name of
     * the API's {@code ErrorCode} value, for example {@code RESOURCE_NOT_FOUND}. A string, so the contract does not
     * depend on the core module.
     */
    private String errorCode;

    /**
     * A human-readable message describing the error.
     * This message is intended to be displayed to the end user or developer
     * to help understand what went wrong.
     */
    private String message;
}
