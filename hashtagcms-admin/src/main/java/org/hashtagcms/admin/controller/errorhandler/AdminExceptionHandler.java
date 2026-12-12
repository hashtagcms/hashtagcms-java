package org.hashtagcms.admin.controller.errorhandler;

import org.hashtagcms.common.web.HashtagAdminController;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

@Slf4j
@ControllerAdvice(annotations = HashtagAdminController.class)
public class AdminExceptionHandler {

    @org.springframework.beans.factory.annotation.Value("${htcms.admin.prefix:/admin}")
    private String adminPrefix = "/admin";

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public String handleMaxUploadSizeExceeded(MaxUploadSizeExceededException e, HttpServletRequest request) {
        log.warn("[admin] Max upload size exceeded: {}", e.getMessage());
        // Back to the form only when the Referer is this site: the header is attacker-controlled.
        String referer = org.hashtagcms.support.web.SafeRedirects.sameOriginOrNull(request, request.getHeader("Referer"));
        String errorMsg = "The uploaded file exceeds the maximum allowed upload size.";
        String encoded = URLEncoder.encode(errorMsg, StandardCharsets.UTF_8);
        if (referer != null && !referer.isBlank()) {
            String sep = referer.contains("?") ? "&" : "?";
            return "redirect:" + referer + sep + "_upload_error=" + encoded;
        }
        return "redirect:" + org.hashtagcms.support.web.ContextPaths.join(adminPrefix, "/gallery/create") + "?_upload_error=" + encoded;
    }
}
