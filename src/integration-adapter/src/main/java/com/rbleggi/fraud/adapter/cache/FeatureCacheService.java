package com.rbleggi.fraud.adapter.cache;

import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.Map;

@Service
public class FeatureCacheService {

    private static final String KEY_PREFIX = "features:";
    private static final Duration TTL = Duration.ofMinutes(5);

    private final RedisTemplate<String, Object> redisTemplate;

    public FeatureCacheService(RedisTemplate<String, Object> redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    @SuppressWarnings("unchecked")
    public Map<String, Object> getFeatures(String accountToken) {
        Object cached = redisTemplate.opsForValue().get(KEY_PREFIX + accountToken);
        return cached instanceof Map ? (Map<String, Object>) cached : Map.of();
    }

    public void updateFeatures(String accountToken, Map<String, Object> features) {
        redisTemplate.opsForValue().set(KEY_PREFIX + accountToken, features, TTL);
    }
}
