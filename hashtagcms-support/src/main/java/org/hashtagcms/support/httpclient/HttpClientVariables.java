package org.hashtagcms.support.httpclient;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties("htcms.http-client")
@Data
public class HttpClientVariables {
    private Integer connectTimeout = 2000;
    private Integer requestTimeOut = 2000;
    private Integer socketTimeout = 2000;
    /** Shared by every service-module call and API call: one connection made concurrent page loads queue and time out. */
    private Integer maxConnTotal = 50;
    private Integer maxConnPerRoute = 20;
}
