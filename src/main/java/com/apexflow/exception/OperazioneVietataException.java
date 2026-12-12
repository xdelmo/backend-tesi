package com.apexflow.exception;

public class OperazioneVietataException extends RuntimeException {

    public OperazioneVietataException(String messaggio) {
        super(messaggio);
    }
}
