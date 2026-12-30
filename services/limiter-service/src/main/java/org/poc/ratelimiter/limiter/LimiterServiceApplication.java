package org.poc.ratelimiter.limiter;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

@SpringBootApplication
@ConfigurationPropertiesScan
public class LimiterServiceApplication {

    public static void main(final String[] args) {
        SpringApplication.run(LimiterServiceApplication.class, args);
    }
}
