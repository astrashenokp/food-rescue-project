package com.example.foodrescue;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

@TestConfiguration(proxyBeanMethods = false)
public class StubChatModelConfiguration {

    @Bean
    @Primary
    StubChatModel stubChatModel() {
        return new StubChatModel();
    }
}
