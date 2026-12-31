package org.poc.ratelimiter.limiter.config;

import org.poc.ratelimiter.limiter.application.CheckService;
import org.poc.ratelimiter.limiter.application.ClientResolver;
import org.poc.ratelimiter.limiter.application.port.in.CheckQuota;
import org.poc.ratelimiter.limiter.application.port.out.QuotaStore;
import org.poc.ratelimiter.limiter.domain.RuleBook;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Wires the check use case from the configured rules and the quota store. */
@Configuration(proxyBeanMethods = false)
public class CheckConfig {

    @Bean
    RuleBook ruleBook(final LimiterProperties properties) {
        return new RuleBook(properties.rules());
    }

    @Bean
    ClientResolver clientResolver(final LimiterProperties properties) {
        return new ClientResolver(properties.demoKeyCount(), properties.proKeyCount());
    }

    @Bean
    CheckQuota checkQuota(final RuleBook rules, final ClientResolver clients, final QuotaStore store) {
        return new CheckService(rules, clients, store);
    }
}
