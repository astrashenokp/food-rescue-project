package com.example.foodrescue.analysis;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class AiClientConfiguration {

    @Bean
    public ChatClient foodPhotoChatClient(ChatClient.Builder builder) {
        return builder
                .defaultSystem("""
                        Ви є асистентом платформи, що передає придатні надлишки їжі благодійникам.
                        Аналізуйте фото партії їжі та відповідайте лише структурованими даними українською мовою.
                        """)
                .build();
    }
}
