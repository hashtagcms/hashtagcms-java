package hashtag.cms.core.exceptions;

import hashtag.cms.core.model.BaseException;

public class ApiException extends BaseException {

    public ApiException(final ErrorCode errorCode, final String msg) {
        super(errorCode, msg);
    }
}
