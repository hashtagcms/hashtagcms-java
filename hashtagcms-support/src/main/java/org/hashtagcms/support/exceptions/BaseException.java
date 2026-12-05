package org.hashtagcms.support.exceptions;

import org.hashtagcms.support.exceptions.ErrorCode;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
public class BaseException extends RuntimeException {
    private final ErrorCode code;


    protected BaseException(final ErrorCode code, final String msg) {
        this(code, msg, null);
    }

    protected BaseException(final ErrorCode code, final String msg, final Throwable causedBy) {
        super(msg, causedBy);
        this.code = code;
    }

}