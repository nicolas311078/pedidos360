package com.pedidos360.users.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * Registro de auditoria generado por el consumidor asincrono
 * "auditoria.pedidos" (exchange topic).
 *
 * El indice sobre event_id sostiene la comprobacion de idempotencia
 * (findFirstByEventId) que se hace antes de cada insercion: sin el, cada
 * mensaje recorre la tabla completa y el consumidor se frena a medida que
 * crece la auditoria (ver docs/STRESS-TEST-KAFKA.md).
 */
@Entity
@Table(name = "audit_entries", indexes = @Index(name = "idx_audit_entries_event_id", columnList = "event_id"))
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AuditEntry {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "event_type", nullable = false)
    private String eventType;

    @Column(name = "event_id")
    private String eventId;

    @Column(name = "order_id")
    private Long orderId;

    @Column(name = "user_email")
    private String userEmail;

    @Column(name = "detail", length = 1000)
    private String detail;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;
}
