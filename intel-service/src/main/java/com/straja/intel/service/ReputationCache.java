package com.straja.intel.service;

import java.time.Duration;
import java.util.Optional;

import com.straja.intel.domain.IpReputation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/** Redis cache. When Redis is down or holds something unreadable, lookups go on without it. */
@Component
public class ReputationCache {

    private static final Logger log = LoggerFactory.getLogger(ReputationCache.class);
    /** Bump the version when {@link IpReputation} changes shape. */
    private static final String PREFIX = "intel:ip:v1:";

    private final StringRedisTemplate redis;
    private final JsonMapper json;

    public ReputationCache(StringRedisTemplate redis, JsonMapper json) {
        this.redis = redis;
        this.json = json;
    }

    /** @param providers the configured providers: adding a key must not serve results made without it */
    public Optional<IpReputation> find(String providers, String ip) {
        try {
            String value = redis.opsForValue().get(PREFIX + providers + ':' + ip);
            return value == null ? Optional.empty() : Optional.of(json.readValue(value, IpReputation.class));
        } catch (DataAccessException | JacksonException e) {
            log.warn("Intel cache read failed: {}", e.getClass().getSimpleName());
            return Optional.empty();
        }
    }

    public void put(String providers, IpReputation reputation, Duration ttl) {
        try {
            redis.opsForValue().set(PREFIX + providers + ':' + reputation.ip(), json.writeValueAsString(reputation), ttl);
        } catch (DataAccessException | JacksonException e) {
            log.warn("Intel cache write failed: {}", e.getClass().getSimpleName());
        }
    }
}
