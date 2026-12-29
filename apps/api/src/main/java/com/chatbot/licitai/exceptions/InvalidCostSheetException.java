package com.chatbot.licitai.exceptions;

public class InvalidCostSheetException extends RuntimeException {

    public InvalidCostSheetException(String message) {
        super(message);
    }

    public InvalidCostSheetException(String message, Throwable cause) {
        super(message, cause);
    }

}
