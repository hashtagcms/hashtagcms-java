package org.hashtagcms.api.dto;

import org.hashtagcms.core.exceptions.ErrorCode;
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
     * The error code that identifies the type of error that occurred.
     * This is an enum value that can be used for programmatic error handling.
     *
     * @see ErrorCode
     */
    private ErrorCode errorCode;

    /**
     * A human-readable message describing the error.
     * This message is intended to be displayed to the end user or developer
     * to help understand what went wrong.
     */
    private String message;
}
