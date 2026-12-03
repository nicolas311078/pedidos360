package com.pedidos360.orders.config;

import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.common.config.TopicConfig;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

/**
 * Declara los topicos de Kafka (EP5) de forma declarativa e idempotente.
 *
 * KafkaAdmin (autoconfigurado por Spring Boot) detecta los beans NewTopic y los
 * crea al arrancar; si ya existen con otra configuracion, los actualiza porque
 * spring.kafka.admin.modify-topic-configs=true. Asi las particiones, replicas,
 * retencion y cleanup.policy quedan definidas en el codigo y no dependen de los
 * valores por defecto del broker.
 *
 * Flujos:
 *  - pedidos.creados.v1 : hechos inmutables; retencion corta (delete).
 *  - pedidos.estados.v1 : ciclo de vida del pedido, clave orderId; compact,delete
 *    conserva siempre el ultimo estado de cada pedido y retencion larga.
 *  - *.DLT : mensajes que fallaron tras los reintentos del consumidor (users).
 */
@Configuration
public class KafkaTopicsConfig {

    /** Sufijo por defecto de Spring Kafka para los dead letter topics. */
    public static final String DLT_SUFFIX = ".DLT";

    private final KafkaTopicsProperties properties;

    public KafkaTopicsConfig(KafkaTopicsProperties properties) {
        this.properties = properties;
    }

    @Bean
    public NewTopic orderCreatedTopic() {
        return build(properties.getTopics().getCreated(),
                properties.getRetention().getCreatedMs(),
                properties.getCleanupPolicy().getCreated());
    }

    @Bean
    public NewTopic orderStatusTopic() {
        return build(properties.getTopics().getStatus(),
                properties.getRetention().getStatusMs(),
                properties.getCleanupPolicy().getStatus());
    }

    @Bean
    public NewTopic orderCreatedDeadLetterTopic() {
        return build(properties.getTopics().getCreated() + DLT_SUFFIX,
                properties.getRetention().getStatusMs(), "delete");
    }

    @Bean
    public NewTopic orderStatusDeadLetterTopic() {
        return build(properties.getTopics().getStatus() + DLT_SUFFIX,
                properties.getRetention().getStatusMs(), "delete");
    }

    private NewTopic build(String name, long retentionMs, String cleanupPolicy) {
        return TopicBuilder.name(name)
                .partitions(properties.getPartitions())
                .replicas(properties.getReplicationFactor())
                .config(TopicConfig.RETENTION_MS_CONFIG, String.valueOf(retentionMs))
                .config(TopicConfig.CLEANUP_POLICY_CONFIG, cleanupPolicy)
                .config(TopicConfig.MIN_IN_SYNC_REPLICAS_CONFIG, String.valueOf(properties.getMinInsyncReplicas()))
                .build();
    }
}
