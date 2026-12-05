package org.hashtagcms.support.exceptions;


public class ApiException extends BaseException {

    public ApiException(final ErrorCode errorCode, final String msg) {
        super(errorCode, msg);
    }
}
