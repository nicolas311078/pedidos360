package com.pedidos360.orders.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Configuracion de Kafka del microservicio de ordenes (EP5).
 *
 * Lee el bloque "kafka:" raiz de application.yaml. Se mantienen dos prefijos
 * distintos a proposito:
 *  - spring.kafka.*  -> configuracion del cliente (brokers, serializadores)
 *  - kafka.*         -> nombres de topicos y parametros de administracion
 *
 * Estos valores SI se usan: KafkaTopicsConfig los convierte en beans NewTopic y
 * KafkaAdmin crea (o actualiza) los topicos al arrancar el servicio.
 */
@Getter
@Setter
@ConfigurationProperties(prefix = "kafka")
public class KafkaTopicsProperties {

    /** Topicos del evento de pedido creado y de cambio de estado. */
    private Topics topics = new Topics();

    /** Particiones por topico: unidad de paralelismo de los consumer groups. */
    private int partitions = 3;

    /** Replicas por particion: tolerancia a la caida de brokers. */
    private int replicationFactor = 3;

    /** Replicas que deben confirmar una escritura (con acks=all). */
    private int minInsyncReplicas = 2;

    private Retention retention = new Retention();
    private CleanupPolicy cleanupPolicy = new CleanupPolicy();

    @Getter
    @Setter
    public static class Topics {
        private String created = "pedidos.creados.v1";
        private String status = "pedidos.estados.v1";
    }

    /** Retencion en milisegundos de cada flujo. */
    @Getter
    @Setter
    public static class Retention {
        /** Pedidos creados: 7 dias (analitica reciente y replay corto). */
        private long createdMs = 604800000L;
        /** Cambios de estado y DLT: 30 dias (trazabilidad del ciclo de vida). */
        private long statusMs = 2592000000L;
    }

    /** cleanup.policy de cada flujo: delete, compact o compact,delete. */
    @Getter
    @Setter
    public static class CleanupPolicy {
        private String created = "delete";
        private String status = "compact,delete";
    }
}
