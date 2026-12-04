package org.hashtagcms.admin.util;

import org.springframework.stereotype.Component;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

@Component("hashtagCmsUtils")
public class HashtagCmsUtils {
    
    private static final DateTimeFormatter DB_DATE_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    /**
     * Get current date formatted for Database (yyyy-MM-dd HH:mm:ss)
     * @return String
     */
    public String getCurrentDate() {
        return LocalDateTime.now().format(DB_DATE_FORMAT);
    }
}
