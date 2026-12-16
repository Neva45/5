package com.edu.quiz.config;
import org.springframework.amqp.core.*;
import org.springframework.context.annotation.*;

@Configuration
public class RabbitTopologyConfig {
    public static final String SAGA_EXCHANGE = "edu.saga.exchange";
    public static final String CONFIRMED_RK = "enrollment.confirmed";
    public static final String CONFIRMED_QUEUE = "enrollment.confirmed.queue";
    public static final String DLX = "edu.dlx.exchange";
    public static final String DLQ_RK = "enrollment.dlq";
    public static final String DLQ = "enrollment.created.dlq";

    @Bean DirectExchange sagaExchange() { return ExchangeBuilder.directExchange(SAGA_EXCHANGE).durable(true).build(); }
    @Bean DirectExchange dlx() { return ExchangeBuilder.directExchange(DLX).durable(true).build(); }
    @Bean Queue confirmedQueue() {
        return QueueBuilder.durable(CONFIRMED_QUEUE)
                .withArgument("x-dead-letter-exchange", DLX)
                .withArgument("x-dead-letter-routing-key", DLQ_RK).build();
    }
    @Bean Queue dlq() { return QueueBuilder.durable(DLQ).build(); }
    @Bean Binding confirmedBinding(Queue confirmedQueue, DirectExchange sagaExchange) {
        return BindingBuilder.bind(confirmedQueue).to(sagaExchange).with(CONFIRMED_RK);
    }
    @Bean Binding dlqBinding(Queue dlq, DirectExchange dlx) {
        return BindingBuilder.bind(dlq).to(dlx).with(DLQ_RK);
    }
}
