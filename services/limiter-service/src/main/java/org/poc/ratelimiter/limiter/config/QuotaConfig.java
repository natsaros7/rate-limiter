package org.poc.ratelimiter.limiter.config;

import java.time.InstantSource;
import org.poc.ratelimiter.limiter.adapter.out.memory.InMemoryQuotaStore;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** The clock and the in-memory counters. The store's scheduled sweep runs because it is a bean. */
@Configuration(proxyBeanMethods = false)
public class QuotaConfig {

    @Bean
    InstantSource instantSource() {
        return InstantSource.system();
    }

    @Bean
    InMemoryQuotaStore quotaStore(final InstantSource clock, final LimiterProperties properties) {
        return new InMemoryQuotaStore(clock, properties.maxCounters());
    }
}
