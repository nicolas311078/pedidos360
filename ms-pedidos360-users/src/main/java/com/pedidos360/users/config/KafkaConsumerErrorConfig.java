package com.pedidos360.users.config;

import com.pedidos360.users.messaging.InvalidEventPayloadException;
import org.apache.kafka.common.TopicPartition;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.FixedBackOff;

/**
 * Manejo de errores de los consumidores Kafka (EP5).
 *
 * - Fallo transitorio (p. ej. la base de datos no responde): se reintenta
 *   {@code kafka.retry.max-attempts} veces cada {@code kafka.retry.interval-ms}.
 * - Agotados los reintentos, o si el payload es invalido (sin reintento), el
 *   registro se publica en el dead letter topic "<topico>.DLT" y se confirma el
 *   offset: un mensaje defectuoso nunca bloquea la particion ni al servicio.
 *
 * Spring Boot aplica este bean CommonErrorHandler a todos los @KafkaListener.
 */
@Configuration
public class KafkaConsumerErrorConfig {

    @Bean
    public DefaultErrorHandler kafkaConsumerErrorHandler(
            KafkaTemplate<String, String> kafkaTemplate,
            @Value("${kafka.retry.interval-ms:2000}") long intervalMs,
            @Value("${kafka.retry.max-attempts:3}") long maxAttempts) {

        // Destino explicito "<topico>.DLT" (misma particion): Spring Kafka 4 cambio el
        // sufijo por defecto a "-dlt" y, sin esto, se autocreaba otro topico en lugar de
        // usar los .DLT declarados por orders (KafkaTopicsConfig) con retencion de 30 dias.
        DeadLetterPublishingRecoverer recoverer = new DeadLetterPublishingRecoverer(kafkaTemplate,
                (record, ex) -> new TopicPartition(record.topic() + ".DLT", record.partition()));
        DefaultErrorHandler handler = new DefaultErrorHandler(recoverer, new FixedBackOff(intervalMs, maxAttempts));
        handler.setCommitRecovered(true);
        handler.addNotRetryableExceptions(InvalidEventPayloadException.class);
        return handler;
    }
}
