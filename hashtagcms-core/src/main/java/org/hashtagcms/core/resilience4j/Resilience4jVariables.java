package org.hashtagcms.core.resilience4j;


import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties("resilience4j.config")
@Data
public class Resilience4jVariables {
    private int failureRateThreshold = 50;
    private int slowCallRateThreshold = 50;
    private int waitDurationInOpenState = 2;
    private int permittedNumberOfCallsInHalfOpenState = 10;
    private int slidingWindowSize = 100;
    private int minimumNumberOfCalls = 10;
    private int slowCallDurationThreshold = 50;
    private int customRetry = 1;
}
