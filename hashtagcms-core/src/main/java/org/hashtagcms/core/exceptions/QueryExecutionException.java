package org.hashtagcms.core.exceptions;

/**
 * Thrown by {@code GenericQueryRepository} when a native query fails. The message is
 * deliberately generic, so a caller that reports {@code getMessage()} (e.g. a module's
 * {@code error} in load-data) never exposes SQL, table names or driver errors to API
 * clients. The original exception is kept as the cause for server-side logs.
 */
public class QueryExecutionException extends RuntimeException {

    public QueryExecutionException(final String message, final Throwable cause) {
        super(message, cause);
    }
}
