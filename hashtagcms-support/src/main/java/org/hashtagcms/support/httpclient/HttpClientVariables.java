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
    private Integer maxConnTotal = 1;
    private Integer maxConnPerRoute = 1;
}
