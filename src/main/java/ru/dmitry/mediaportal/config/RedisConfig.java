package ru.dmitry.mediaportal.config;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceClientConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import io.lettuce.core.ClientOptions;
import io.lettuce.core.SocketOptions;
import io.lettuce.core.TimeoutOptions;

import java.time.Duration;

@Configuration
public class RedisConfig {
    @Bean
    @Primary
    LettuceConnectionFactory cacheRedisConnectionFactory(
            @Value("${spring.data.redis.host:localhost}") String host,
            @Value("${spring.data.redis.port:6379}") int port,
            @Value("${spring.data.redis.connect-timeout:1s}") Duration connectTimeout,
            @Value("${spring.data.redis.timeout:1s}") Duration timeout) {
        return connectionFactory(host, port, connectTimeout, timeout);
    }

    @Bean
    LettuceConnectionFactory analyticsRedisConnectionFactory(
            @Value("${app.analytics.redis.host:localhost}") String host,
            @Value("${app.analytics.redis.port:6380}") int port,
            @Value("${spring.data.redis.connect-timeout:1s}") Duration connectTimeout,
            @Value("${spring.data.redis.timeout:1s}") Duration timeout) {
        return connectionFactory(host, port, connectTimeout, timeout);
    }

    @Bean
    @Primary
    StringRedisTemplate analyticsRedisTemplate(
            @Qualifier("analyticsRedisConnectionFactory") LettuceConnectionFactory connectionFactory) {
        return new StringRedisTemplate(connectionFactory);
    }

    @Bean
    StringRedisTemplate cacheRedisTemplate(
            @Qualifier("cacheRedisConnectionFactory") LettuceConnectionFactory connectionFactory) {
        return new StringRedisTemplate(connectionFactory);
    }

    private LettuceConnectionFactory connectionFactory(String host, int port,
            Duration connectTimeout, Duration timeout) {
        var options = ClientOptions.builder()
                .socketOptions(SocketOptions.builder().connectTimeout(connectTimeout).build())
                .timeoutOptions(TimeoutOptions.enabled())
                .build();
        var client = LettuceClientConfiguration.builder()
                .clientOptions(options)
                .commandTimeout(timeout)
                .build();
        return new LettuceConnectionFactory(new RedisStandaloneConfiguration(host, port), client);
    }
}
