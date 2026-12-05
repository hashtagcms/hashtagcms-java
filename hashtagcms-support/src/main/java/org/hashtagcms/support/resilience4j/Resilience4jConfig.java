package org.hashtagcms.support.resilience4j;

import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.retry.RetryConfig;
import io.github.resilience4j.retry.RetryRegistry;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

@Configuration
public class Resilience4jConfig {

    @Bean
    public CircuitBreakerRegistry customCircuitBreakerRegistry(final Resilience4jVariables resilience4jVariables) {

        CircuitBreakerConfig config = CircuitBreakerConfig.custom()
                .failureRateThreshold(resilience4jVariables.getFailureRateThreshold())
                .slidingWindow(resilience4jVariables.getSlidingWindowSize(), resilience4jVariables.getMinimumNumberOfCalls(), CircuitBreakerConfig.SlidingWindowType.COUNT_BASED)
                .slowCallRateThreshold(resilience4jVariables.getSlowCallRateThreshold())
                .waitDurationInOpenState(Duration.ofMillis(resilience4jVariables.getWaitDurationInOpenState()))
                .slowCallDurationThreshold(Duration.ofMillis(resilience4jVariables.getSlowCallDurationThreshold()))
                .permittedNumberOfCallsInHalfOpenState(resilience4jVariables.getPermittedNumberOfCallsInHalfOpenState())
                .build();

        return CircuitBreakerRegistry.of(config);
    }

    @Bean
    public RetryRegistry customRetryRegistry(final Resilience4jVariables resilience4jVariables) {
        RetryConfig config = RetryConfig.custom()
                .maxAttempts(resilience4jVariables.getCustomRetry())
                .build();

        return RetryRegistry.of(config);
    }

}
