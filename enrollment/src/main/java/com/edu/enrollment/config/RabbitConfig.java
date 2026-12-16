package com.edu.enrollment.config;
import org.springframework.amqp.core.*;
import org.springframework.context.annotation.*;

@Configuration
public class RabbitConfig {
    public static final String SAGA_EXCHANGE = "edu.saga.exchange";
    public static final String REPLIES_QUEUE = "saga.replies.queue";
    public static final String REPLIES_RK = "saga.reply";

    public static final String CATALOG_CMD_RK = "catalog.command";
    public static final String PAYMENT_CMD_RK = "payment.command";
    public static final String CONFIRMED_RK   = "enrollment.confirmed";

    @Bean DirectExchange sagaExchange() { return ExchangeBuilder.directExchange(SAGA_EXCHANGE).durable(true).build(); }
    @Bean Queue repliesQueue() { return QueueBuilder.durable(REPLIES_QUEUE).build(); }
    @Bean Binding repliesBinding(Queue repliesQueue, DirectExchange sagaExchange) {
        return BindingBuilder.bind(repliesQueue).to(sagaExchange).with(REPLIES_RK);
    }
}
