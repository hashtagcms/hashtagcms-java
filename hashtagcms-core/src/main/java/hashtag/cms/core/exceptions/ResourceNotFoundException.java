package hashtag.cms.core.exceptions;

import hashtag.cms.core.model.BaseException;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

@ResponseStatus(code = HttpStatus.BAD_REQUEST)
public class ResourceNotFoundException extends BaseException {

    public ResourceNotFoundException(final String msg) {
        super(ErrorCode.RESOURCE_NOT_FOUND, msg);
    }

    public ResourceNotFoundException(final ErrorCode errorCode, final String msg) {
        super(errorCode, msg);
    }
}
