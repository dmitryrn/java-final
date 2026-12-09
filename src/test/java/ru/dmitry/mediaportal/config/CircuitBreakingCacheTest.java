package ru.dmitry.mediaportal.config;

import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import org.junit.jupiter.api.Test;
import org.springframework.cache.Cache;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

class CircuitBreakingCacheTest {
    @Test
    void skipsCacheFillAfterReadFailureInSameRequest() {
        var breaker = CircuitBreaker.ofDefaults("test");
        var delegate = mock(Cache.class);
        var cache = new CircuitBreakingCache(delegate, breaker);
        doThrow(new RedisConnectionFailureException("unavailable")).when(delegate).get("key");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(new MockHttpServletRequest()));

        try {
            assertThatThrownBy(() -> cache.get("key")).isInstanceOf(RedisConnectionFailureException.class);
            cache.put("key", "value");
            verify(delegate, never()).put(any(), any());
        } finally {
            RequestContextHolder.resetRequestAttributes();
        }

        cache.put("key", "value");
        verify(delegate).put("key", "value");
    }

    @Test
    void countsOnlyRedisFailures() {
        var breaker = new CacheConfig().cacheCircuitBreaker();
        var delegate = mock(Cache.class);
        var cache = new CircuitBreakingCache(delegate, breaker);

        when(delegate.get("key")).thenThrow(new IllegalStateException("unrelated"));
        for (int i = 0; i < 5; i++) {
            assertThatThrownBy(() -> cache.get("key")).isInstanceOf(IllegalStateException.class);
        }
        assertThat(breaker.getState()).isEqualTo(CircuitBreaker.State.CLOSED);
        assertThat(breaker.getMetrics().getNumberOfBufferedCalls()).isZero();

        doThrow(new RedisConnectionFailureException("unavailable")).when(delegate).get("key");
        for (int i = 0; i < 5; i++) {
            assertThatThrownBy(() -> cache.get("key")).isInstanceOf(RedisConnectionFailureException.class);
        }
        assertThat(breaker.getState()).isEqualTo(CircuitBreaker.State.OPEN);
    }

    @Test
    void opensAfterRedisFailuresAndAllowsRecovery() {
        var breaker = CircuitBreaker.of("test", CircuitBreakerConfig.custom()
                .slidingWindowSize(2)
                .minimumNumberOfCalls(2)
                .failureRateThreshold(50)
                .permittedNumberOfCallsInHalfOpenState(1)
                .build());
        var delegate = mock(Cache.class);
        var cache = new CircuitBreakingCache(delegate, breaker);
        when(delegate.get("key")).thenThrow(new RedisConnectionFailureException("unavailable"));

        assertThatThrownBy(() -> cache.get("key")).isInstanceOf(RedisConnectionFailureException.class);
        assertThatThrownBy(() -> cache.get("key")).isInstanceOf(RedisConnectionFailureException.class);
        assertThat(breaker.getState()).isEqualTo(CircuitBreaker.State.OPEN);

        assertThatThrownBy(() -> cache.get("key")).isInstanceOf(CallNotPermittedException.class);
        assertThatThrownBy(() -> cache.put("key", "value")).isInstanceOf(CallNotPermittedException.class);
        assertThatThrownBy(() -> cache.evict("key")).isInstanceOf(CallNotPermittedException.class);
        verify(delegate, times(2)).get("key");
        verify(delegate, never()).put(any(), any());
        verify(delegate, never()).evict(any());

        breaker.transitionToHalfOpenState();
        reset(delegate);
        when(delegate.get("key")).thenReturn(null);
        assertThat(cache.get("key")).isNull();
        assertThat(breaker.getState()).isEqualTo(CircuitBreaker.State.CLOSED);
        verify(delegate).get("key");
    }
}
