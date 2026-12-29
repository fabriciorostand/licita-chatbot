package com.chatbot.licitai.domains.biddingresult.pncp;

public record AskedPurchase(String cnpj, String unit, String modality, String number, String process, String object, int year) {

    public AskedPurchase {
        unit = filled(unit);
        number = filled(number);
        process = filled(process);
        object = filled(object);
    }

    public boolean hasOnlyObject() {
        return object != null && number == null && process == null;
    }

    private static String filled(String text) {
        return text == null || text.isBlank() ? null : text.strip();
    }

}
