package com.chatbot.licitai.exceptions;

public class PdfWithoutTextException extends RuntimeException {

    public PdfWithoutTextException(String message) {
        super(message);
    }

}
