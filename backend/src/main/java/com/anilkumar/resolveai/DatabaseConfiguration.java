package com.anilkumar.resolveai;

import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

@Configuration
class DatabaseConfiguration {
    @Bean
    static BeanFactoryPostProcessor requireDatabaseSettings(Environment environment) {
        return beanFactory -> {
            for (String property : new String[] {
                    "spring.datasource.url", "spring.datasource.username", "spring.datasource.password"
            }) {
                String value = environment.getRequiredProperty(property);
                if (environment.resolveRequiredPlaceholders(value).isBlank()) {
                    throw new IllegalStateException("Explicit database connection settings are required");
                }
            }
        };
    }
}
