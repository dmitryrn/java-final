package ru.dmitry.mediaportal.config;

import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import org.springframework.cache.Cache;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;

import java.util.concurrent.Callable;
import java.util.function.Supplier;

final class CircuitBreakingCache implements Cache {
    private static final String READ_FAILED = CircuitBreakingCache.class.getName() + ".readFailed";
    private final Cache delegate;
    private final CircuitBreaker breaker;

    CircuitBreakingCache(Cache delegate, CircuitBreaker breaker) {
        this.delegate = delegate;
        this.breaker = breaker;
    }

    @Override
    public String getName() {
        return delegate.getName();
    }

    @Override
    public Object getNativeCache() {
        return delegate.getNativeCache();
    }

    @Override
    public ValueWrapper get(Object key) {
        return read(() -> delegate.get(key));
    }

    @Override
    public <T> T get(Object key, Class<T> type) {
        return read(() -> delegate.get(key, type));
    }

    @Override
    public <T> T get(Object key, Callable<T> valueLoader) {
        return read(() -> delegate.get(key, valueLoader));
    }

    @Override
    public void put(Object key, Object value) {
        var request = RequestContextHolder.getRequestAttributes();
        if (request != null && Boolean.TRUE.equals(request.getAttribute(READ_FAILED, RequestAttributes.SCOPE_REQUEST))) {
            return;
        }
        breaker.executeRunnable(() -> delegate.put(key, value));
    }

    @Override
    public ValueWrapper putIfAbsent(Object key, Object value) {
        return breaker.executeSupplier(() -> delegate.putIfAbsent(key, value));
    }

    @Override
    public void evict(Object key) {
        breaker.executeRunnable(() -> delegate.evict(key));
    }

    @Override
    public boolean evictIfPresent(Object key) {
        return breaker.executeSupplier(() -> delegate.evictIfPresent(key));
    }

    @Override
    public void clear() {
        breaker.executeRunnable(delegate::clear);
    }

    @Override
    public boolean invalidate() {
        return breaker.executeSupplier(delegate::invalidate);
    }

    private <T> T read(Supplier<T> operation) {
        try {
            return breaker.executeSupplier(operation);
        } catch (RuntimeException exception) {
            var request = RequestContextHolder.getRequestAttributes();
            if (request != null) {
                request.setAttribute(READ_FAILED, true, RequestAttributes.SCOPE_REQUEST);
            }
            throw exception;
        }
    }
}
