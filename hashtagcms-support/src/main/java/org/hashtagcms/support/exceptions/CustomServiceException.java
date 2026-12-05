package org.hashtagcms.support.exceptions;

public class CustomServiceException extends Exception {

    public CustomServiceException(final String message) {
        super(message);
    }

    public CustomServiceException(final String message, final Throwable tr) {
        super(message, tr);
    }

    public CustomServiceException(final String errorCode, final String message, final Throwable tr) {
        super(errorCode + ":" + message, tr);
    }
}
