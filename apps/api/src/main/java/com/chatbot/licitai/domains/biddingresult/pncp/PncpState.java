package com.chatbot.licitai.domains.biddingresult.pncp;

import com.fasterxml.jackson.annotation.JsonProperty;

public record PncpState(

        @JsonProperty("siglaUF") String code

) {
}
