package com.pedidos360.users.messaging;

import com.pedidos360.users.messaging.event.OrderStatusChangedEvent;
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
 * Consumidor Kafka del evento "pedido.estado.actualizado" (EP5).
 *
 * Usa un consumer group distinto del de pedidos creados (kafka.status-group)
 * para que ambos flujos avancen con offsets independientes.
 *
 * Los errores los maneja KafkaConsumerErrorConfig: payload invalido -> DLT sin
 * reintento; fallo al procesar -> reintentos acotados y luego DLT.
 */
@Component
@RequiredArgsConstructor
public class KafkaOrderStatusConsumer {

    private static final Logger log = LoggerFactory.getLogger(KafkaOrderStatusConsumer.class);

    private final ObjectMapper objectMapper;
    private final OrderAnalyticsService analyticsService;

    @KafkaListener(topics = "${kafka.topics.status}", groupId = "${kafka.status-group}")
    public void onMessage(String payload, Acknowledgment ack) {
        OrderStatusChangedEvent event = parse(payload);
        analyticsService.recordStatusChanged(event);
        ack.acknowledge();
    }

    private OrderStatusChangedEvent parse(String payload) {
        OrderStatusChangedEvent event;
        try {
            event = objectMapper.readValue(payload.getBytes(StandardCharsets.UTF_8), OrderStatusChangedEvent.class);
        } catch (Exception ex) {
            log.error("Payload invalido en el topico de estados: {}", payload, ex);
            throw new InvalidEventPayloadException("Payload invalido en estados de pedido", ex);
        }
        if (event == null || event.orderId() == null) {
            log.error("Evento de estado sin orderId: {}", payload);
            throw new InvalidEventPayloadException("Evento de estado sin orderId");
        }
        return event;
    }
}
