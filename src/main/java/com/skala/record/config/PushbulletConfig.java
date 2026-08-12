package com.skala.record.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestTemplate;

@Configuration
@EnableConfigurationProperties(PushbulletProperties.class)
public class PushbulletConfig {

    @Bean
    public RestTemplate pushbulletRestTemplate() {
        return new RestTemplate();
    }
}
