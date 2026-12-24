package io.github.novitanurmalasari.erp.config;

import java.time.Clock;

import io.github.novitanurmalasari.erp.auth.RateLimitProperties;
import io.github.novitanurmalasari.erp.common.RateLimiters;
import io.github.novitanurmalasari.erp.common.RedisSlidingWindowLimiter;
import io.github.novitanurmalasari.erp.common.SlidingWindowLimiter;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.StringRedisTemplate;

@Configuration(proxyBeanMethods = false)
class RateLimiterConfig {

    /**
     * app.rate-limit.store=memory (default) counts per instance; redis shares the count between
     * all instances, so running three backends does not triple the limits.
     */
    @Bean
    RateLimiters rateLimiters(RateLimitProperties properties, Clock clock, ObjectProvider<StringRedisTemplate> redis) {
        if (properties.store() == RateLimitProperties.Store.REDIS) {
            StringRedisTemplate template = redis.getObject();
            return (name, max, window) -> new RedisSlidingWindowLimiter(template, name, max, window, clock);
        }
        return (name, max, window) -> new SlidingWindowLimiter(max, window, clock);
    }
}
