package com.smartfootball.common.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

@Configuration(proxyBeanMethods = false)
@EnableScheduling
public class MessagingConfiguration {
    public static final String DOMAIN_EXCHANGE = "sfa.domain.events";
    @Bean TopicExchange domainEventsExchange() { return new TopicExchange(DOMAIN_EXCHANGE, true, false); }
    @Bean Jackson2JsonMessageConverter jacksonMessageConverter(ObjectMapper mapper) { return new Jackson2JsonMessageConverter(mapper); }
}
