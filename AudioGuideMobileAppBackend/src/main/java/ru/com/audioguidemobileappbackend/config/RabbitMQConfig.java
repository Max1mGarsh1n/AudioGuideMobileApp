package ru.com.audioguidemobileappbackend.config;

import org.springframework.amqp.core.AcknowledgeMode;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.rabbit.config.SimpleRabbitListenerContainerFactory;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RabbitMQConfig {

    // Названия очередей
    public static final String TRANSLATION_QUEUE = "translation.queue";
    public static final String AUDIO_QUEUE       = "audio.queue";

    // Dead Letter очереди — сюда попадают сообщения после исчерпания попыток
    public static final String TRANSLATION_DLQ = "translation.dlq";
    public static final String AUDIO_DLQ       = "audio.dlq";

    // Exchange
    public static final String EXCHANGE      = "tour.exchange";
    public static final String DLX_EXCHANGE  = "tour.dlx";

    // Routing keys
    public static final String TRANSLATION_ROUTING_KEY = "translation";
    public static final String AUDIO_ROUTING_KEY       = "audio";

    // ---- Exchange ----

    @Bean
    public DirectExchange tourExchange() {
        return new DirectExchange(EXCHANGE);
    }

    @Bean
    public DirectExchange deadLetterExchange() {
        return new DirectExchange(DLX_EXCHANGE);
    }

    // ---- Основные очереди ----

    @Bean
    public Queue translationQueue() {
        return QueueBuilder.durable(TRANSLATION_QUEUE)
                .withArgument("x-dead-letter-exchange", DLX_EXCHANGE)
                .withArgument("x-dead-letter-routing-key", TRANSLATION_ROUTING_KEY)
                .build();
    }

    @Bean
    public Queue audioQueue() {
        return QueueBuilder.durable(AUDIO_QUEUE)
                .withArgument("x-dead-letter-exchange", DLX_EXCHANGE)
                .withArgument("x-dead-letter-routing-key", AUDIO_ROUTING_KEY)
                .build();
    }

    // ---- Dead Letter очереди ----

    @Bean
    public Queue translationDlq() {
        return QueueBuilder.durable(TRANSLATION_DLQ).build();
    }

    @Bean
    public Queue audioDlq() {
        return QueueBuilder.durable(AUDIO_DLQ).build();
    }

    // ---- Bindings ----

    @Bean
    public Binding translationBinding() {
        return BindingBuilder.bind(translationQueue())
                .to(tourExchange())
                .with(TRANSLATION_ROUTING_KEY);
    }

    @Bean
    public Binding audioBinding() {
        return BindingBuilder.bind(audioQueue())
                .to(tourExchange())
                .with(AUDIO_ROUTING_KEY);
    }

    @Bean
    public Binding translationDlqBinding() {
        return BindingBuilder.bind(translationDlq())
                .to(deadLetterExchange())
                .with(TRANSLATION_ROUTING_KEY);
    }

    @Bean
    public Binding audioDlqBinding() {
        return BindingBuilder.bind(audioDlq())
                .to(deadLetterExchange())
                .with(AUDIO_ROUTING_KEY);
    }

    // ---- Jackson конвертер — сообщения в JSON ----

    @Bean
    public Jackson2JsonMessageConverter messageConverter() {
        return new Jackson2JsonMessageConverter();
    }

    @Bean
    public RabbitTemplate rabbitTemplate(ConnectionFactory connectionFactory) {
        RabbitTemplate template = new RabbitTemplate(connectionFactory);
        template.setMessageConverter(messageConverter());
        return template;
    }

    @Bean
    public SimpleRabbitListenerContainerFactory rabbitListenerContainerFactory(
            ConnectionFactory connectionFactory
    ) {
        SimpleRabbitListenerContainerFactory factory = new SimpleRabbitListenerContainerFactory();
        factory.setConnectionFactory(connectionFactory);
        factory.setMessageConverter(messageConverter());
        // manual ack — воркер сам подтверждает после успешной обработки
        factory.setAcknowledgeMode(AcknowledgeMode.MANUAL);
        return factory;
    }
}
