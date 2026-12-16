package com.edu.catalog.config;
import org.springframework.amqp.core.*;
import org.springframework.context.annotation.*;

@Configuration
public class RabbitConfig {
    public static final String SAGA_EXCHANGE = "edu.saga.exchange";
    public static final String COMMANDS_QUEUE = "catalog.commands.queue";
    public static final String COMMANDS_RK = "catalog.command";
    public static final String REPLIES_QUEUE = "saga.replies.queue";
    public static final String REPLIES_RK = "saga.reply";

    @Bean DirectExchange sagaExchange() { return ExchangeBuilder.directExchange(SAGA_EXCHANGE).durable(true).build(); }
    @Bean Queue commandsQueue() { return QueueBuilder.durable(COMMANDS_QUEUE).build(); }
    @Bean Queue repliesQueue() { return QueueBuilder.durable(REPLIES_QUEUE).build(); }
    @Bean Binding commandsBinding(Queue commandsQueue, DirectExchange sagaExchange) {
        return BindingBuilder.bind(commandsQueue).to(sagaExchange).with(COMMANDS_RK);
    }
    @Bean Binding repliesBinding(Queue repliesQueue, DirectExchange sagaExchange) {
        return BindingBuilder.bind(repliesQueue).to(sagaExchange).with(REPLIES_RK);
    }
}
