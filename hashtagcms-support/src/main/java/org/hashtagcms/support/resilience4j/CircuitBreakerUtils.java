package org.hashtagcms.support.resilience4j;

import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.Optional;

@lombok.extern.slf4j.Slf4j
@Service
public class CircuitBreakerUtils {

    @Autowired
    private CircuitBreakerRegistry circuitBreakerRegistry;

    public void registerCB(final String cbType) {
        log.debug("Registering circuit breaker for {}", cbType);
        Optional<CircuitBreaker> existing = circuitBreakerRegistry.getAllCircuitBreakers().stream()
                .filter(cb -> cb.getName().equals(cbType))
                .findFirst();

        if (existing.isEmpty()) {
            circuitBreakerRegistry.circuitBreaker(cbType);
        } else if (existing.get().getState().equals(CircuitBreaker.State.CLOSED)) {
            log.debug("CircuitBreaker for {} is {}", cbType, CircuitBreaker.State.CLOSED);
        }
    }
}
