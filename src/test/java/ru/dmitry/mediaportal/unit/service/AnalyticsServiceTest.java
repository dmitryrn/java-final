package ru.dmitry.mediaportal.unit.service;

import ru.dmitry.mediaportal.service.AnalyticsService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.DefaultTypedTuple;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ZSetOperations;
import org.springframework.data.redis.core.script.RedisScript;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AnalyticsServiceTest {
    @Mock
    private StringRedisTemplate redis;
    @Mock
    private ZSetOperations<String, String> sortedSets;

    @Test
    void recordsViewInCounterAndRanking() {
        UUID id = UUID.randomUUID();
        when(redis.execute(org.mockito.ArgumentMatchers.<RedisScript<Long>>any(), anyList(), eq(id.toString())))
                .thenReturn(3L);

        assertThat(new AnalyticsService(redis).registerView(id)).isEqualTo(3);

        verify(redis).execute(org.mockito.ArgumentMatchers.<RedisScript<Long>>any(),
                argThat(keys -> keys.size() == 2
                        && keys.get(0).equals("content:views:total:" + id)
                        && keys.get(1).matches("content:popular:\\d{10}")), eq(id.toString()));
    }

    @Test
    void returnsZeroWhenCounterResultIsNull() {
        assertThat(new AnalyticsService(redis).registerView(UUID.randomUUID())).isZero();
    }

    @Test
    void returnsRankedValidIdsAndIgnoresMalformedMembers() {
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        Set<ZSetOperations.TypedTuple<String>> entries = new LinkedHashSet<>();
        entries.add(new DefaultTypedTuple<>(first.toString(), 5.0));
        entries.add(new DefaultTypedTuple<>("invalid-uuid", 4.0));
        entries.add(new DefaultTypedTuple<>(second.toString(), 2.0));
        when(redis.opsForZSet()).thenReturn(sortedSets);
        when(sortedSets.reverseRangeWithScores(anyString(), eq(0L), eq(9L))).thenReturn(entries);

        assertThat(new AnalyticsService(redis).topContent(10))
                .containsExactly(
                        org.assertj.core.api.Assertions.entry(first, 5L),
                        org.assertj.core.api.Assertions.entry(second, 2L));
    }

    @Test
    void returnsEmptyRankingWhenRedisReturnsNull() {
        when(redis.opsForZSet()).thenReturn(sortedSets);

        assertThat(new AnalyticsService(redis).topContent(10)).isEmpty();
    }
}
