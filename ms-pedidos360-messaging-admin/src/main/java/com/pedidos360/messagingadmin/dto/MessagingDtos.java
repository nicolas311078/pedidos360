package com.pedidos360.messagingadmin.dto;

/**
 * Contratos del servicio admin de mensajeria. Son identicos a los que ya
 * consume el frontend (FRONTEND/src/api/messaging.ts) para Rabbit y los nuevos
 * de Kafka (EP5).
 */
public final class MessagingDtos {

    private MessagingDtos() {
    }

    public record QueueInfo(
            String name,
            String type,
            boolean durable,
            long messages,
            long messagesReady,
            long messagesUnacknowledged,
            long consumers,
            String state) {
    }

    public record ExchangeInfo(String name, String type, boolean durable, boolean internal) {
    }

    public record BindingInfo(String source, String destination, String destinationType, String routingKey) {
    }

    public record NodeInfo(String name, String type, boolean running) {
    }

    public record NewQueue(
            String name,
            boolean durable,
            boolean quorum,
            String deadLetterExchange,
            String deadLetterRoutingKey) {
    }

    public record NewExchange(String name, String type, boolean durable) {
    }

    public record NewBinding(String exchange, String queue, String routingKey) {
    }

    /** Topico con su configuracion: particiones, replicas, retencion y cleanup.policy. */
    public record KafkaTopicInfo(
            String name,
            int partitions,
            int replicationFactor,
            Long retentionMs,
            String cleanupPolicy,
            Integer minInsyncReplicas) {
    }

    public record KafkaGroupInfo(
            String groupId,
            String state,
            int members,
            long lag,
            java.util.List<String> topics) {
    }

    public record NewKafkaTopic(String name, int partitions, int replicationFactor) {
    }

    /** Cambios de configuracion de un topico existente (los campos nulos no se tocan). */
    public record UpdateTopicConfig(Long retentionMs, String cleanupPolicy) {
    }

    /** Nuevo total de particiones (Kafka solo permite aumentarlas). */
    public record UpdatePartitions(int partitions) {
    }

    /**
     * Reinicio de offsets de un consumer group: "earliest" (reprocesar todo,
     * replay) o "latest" (saltar lo pendiente). Si topic es nulo se aplica a
     * todos los topicos que el grupo tiene confirmados.
     */
    public record ResetOffsets(String topic, String to) {
    }
}
