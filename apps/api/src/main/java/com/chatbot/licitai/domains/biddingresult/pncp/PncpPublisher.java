package com.chatbot.licitai.domains.biddingresult.pncp;

public record PncpPublisher(String cnpj, String unit, boolean onlySameProcess) {

    public static PncpPublisher ofAgency(String cnpj) {
        return new PncpPublisher(cnpj, null, false);
    }

    public static PncpPublisher ofUnit(String cnpj, String unit) {
        return new PncpPublisher(cnpj, unit, false);
    }

    public static PncpPublisher ofLevel(String cnpj) {
        return new PncpPublisher(cnpj, null, true);
    }

}
