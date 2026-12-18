package com.codeleap.judge;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.listener.ChannelTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;

@Configuration
public class JudgeEventsConfig {

    @Bean
    @ConditionalOnProperty(name = "judge.events.redis-enabled", havingValue = "true", matchIfMissing = true)
    RedisMessageListenerContainer judgeEventsListenerContainer(RedisConnectionFactory connectionFactory,
                                                               JudgeCompletionEventService eventService) {
        RedisMessageListenerContainer container = new RedisMessageListenerContainer();
        container.setConnectionFactory(connectionFactory);
        container.addMessageListener(eventService, new ChannelTopic(JudgeCompletionEventService.CHANNEL));
        return container;
    }
}
