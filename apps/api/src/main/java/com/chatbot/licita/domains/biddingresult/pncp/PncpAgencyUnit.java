package com.chatbot.licita.domains.biddingresult.pncp;

import com.fasterxml.jackson.annotation.JsonProperty;

public record PncpAgencyUnit(

        @JsonProperty("codigoUnidade") String code,
        @JsonProperty("municipio") PncpCity city

) {
}
