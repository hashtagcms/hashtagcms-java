package org.hashtagcms.core.exceptions;

import org.hashtagcms.core.model.BaseException;

public class ApiException extends BaseException {

    public ApiException(final ErrorCode errorCode, final String msg) {
        super(errorCode, msg);
    }
}
