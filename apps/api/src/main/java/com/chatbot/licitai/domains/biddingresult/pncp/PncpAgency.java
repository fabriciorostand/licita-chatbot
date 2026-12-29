package com.chatbot.licitai.domains.biddingresult.pncp;

import com.fasterxml.jackson.annotation.JsonProperty;

public record PncpAgency(

        @JsonProperty("cnpj") String cnpj,
        @JsonProperty("razaoSocial") String name

) {

    public String root() {
        return new Cnpj(cnpj).root();
    }

    public PncpAgency headOffice() {
        return new PncpAgency(new Cnpj(cnpj).headOffice().text(), name);
    }

}
