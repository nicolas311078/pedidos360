package com.pedidos360.users.messaging;

import com.pedidos360.users.messaging.event.OrderCreatedEvent;
import com.pedidos360.users.service.OrderAnalyticsService;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;

/**
 * Consumidor Kafka del evento "pedido.creado" (EP5).
 *
 * El consumer group se lee de application.yaml (kafka.created-group), igual
 * que el topico (kafka.topics.created). El ACK es manual: se confirma solo
 * cuando la analitica se guardo.
 *
 * Manejo de errores (ver KafkaConsumerErrorConfig):
 *  - payload invalido -> InvalidEventPayloadException: sin reintento, va al DLT.
 *  - fallo al procesar -> se relanza: reintentos acotados y luego al DLT.
 * Asi un mensaje defectuoso se registra en log y se aparta sin detener el consumo.
 *
 * Este consumidor convive con NotificationConsumer (RabbitMQ): son flujos
 * distintos y no se pisan.
 */
@Component
@RequiredArgsConstructor
public class KafkaOrderCreatedConsumer {

    private static final Logger log = LoggerFactory.getLogger(KafkaOrderCreatedConsumer.class);

    private final ObjectMapper objectMapper;
    private final OrderAnalyticsService analyticsService;

    @KafkaListener(topics = "${kafka.topics.created}", groupId = "${kafka.created-group}")
    public void onMessage(String payload, Acknowledgment ack) {
        OrderCreatedEvent event = parse(payload);
        analyticsService.recordCreated(event);
        ack.acknowledge();
    }

    private OrderCreatedEvent parse(String payload) {
        OrderCreatedEvent event;
        try {
            event = objectMapper.readValue(payload.getBytes(StandardCharsets.UTF_8), OrderCreatedEvent.class);
        } catch (Exception ex) {
            log.error("Payload invalido en el topico de pedidos creados: {}", payload, ex);
            throw new InvalidEventPayloadException("Payload invalido en pedidos creados", ex);
        }
        if (event == null || event.orderId() == null) {
            log.error("Evento de pedido creado sin orderId: {}", payload);
            throw new InvalidEventPayloadException("Evento de pedido creado sin orderId");
        }
        return event;
    }
}
