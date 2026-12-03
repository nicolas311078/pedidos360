package com.pedidos360.users.messaging;

/**
 * El mensaje de Kafka no se puede interpretar (JSON roto o campos obligatorios
 * ausentes). Reintentar no sirve: el manejador de errores lo envia directo al
 * dead letter topic (<topico>.DLT) para que no bloquee la particion.
 */
public class InvalidEventPayloadException extends RuntimeException {

    public InvalidEventPayloadException(String message) {
        super(message);
    }

    public InvalidEventPayloadException(String message, Throwable cause) {
        super(message, cause);
    }
}
