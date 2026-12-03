package com.pedidos360.messagingadmin.controller;

import org.apache.kafka.common.errors.GroupIdNotFoundException;
import org.apache.kafka.common.errors.GroupNotEmptyException;
import org.apache.kafka.common.errors.InvalidPartitionsException;
import org.apache.kafka.common.errors.InvalidReplicationFactorException;
import org.apache.kafka.common.errors.InvalidTopicException;
import org.apache.kafka.common.errors.TopicExistsException;
import org.apache.kafka.common.errors.UnknownTopicOrPartitionException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.Map;
import java.util.concurrent.ExecutionException;

/**
 * Traduce los errores del AdminClient de Kafka a codigos HTTP utiles.
 *
 * AdminClient envuelve el error real en ExecutionException (por el .get() del
 * KafkaFuture); aqui se desenvuelve para responder 404/409/400 en lugar de 500.
 */
@RestControllerAdvice(assignableTypes = KafkaController.class)
public class KafkaExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(KafkaExceptionHandler.class);

    @ExceptionHandler(ExecutionException.class)
    public ResponseEntity<Map<String, String>> handleExecution(ExecutionException ex) {
        return handle(ex.getCause() != null ? ex.getCause() : ex);
    }

    @ExceptionHandler({IllegalArgumentException.class, IllegalStateException.class})
    public ResponseEntity<Map<String, String>> handleRequest(RuntimeException ex) {
        return handle(ex);
    }

    private ResponseEntity<Map<String, String>> handle(Throwable cause) {
        HttpStatus status = statusFor(cause);
        if (status.is5xxServerError()) {
            log.error("Error de Kafka en la API de administracion", cause);
        } else {
            log.warn("Operacion de Kafka rechazada ({}): {}", status.value(), cause.getMessage());
        }
        String message = cause.getMessage() == null ? cause.getClass().getSimpleName() : cause.getMessage();
        return ResponseEntity.status(status).body(Map.of("error", message));
    }

    private HttpStatus statusFor(Throwable cause) {
        if (cause instanceof UnknownTopicOrPartitionException || cause instanceof GroupIdNotFoundException) {
            return HttpStatus.NOT_FOUND;
        }
        if (cause instanceof TopicExistsException || cause instanceof GroupNotEmptyException
                || cause instanceof IllegalStateException) {
            return HttpStatus.CONFLICT;
        }
        if (cause instanceof InvalidPartitionsException || cause instanceof InvalidReplicationFactorException
                || cause instanceof InvalidTopicException || cause instanceof IllegalArgumentException) {
            return HttpStatus.BAD_REQUEST;
        }
        return HttpStatus.INTERNAL_SERVER_ERROR;
    }
}
