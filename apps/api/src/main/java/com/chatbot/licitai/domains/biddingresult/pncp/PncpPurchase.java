package com.chatbot.licitai.domains.biddingresult.pncp;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Set;

public record PncpPurchase(

        @JsonProperty("numeroControlePNCP") String controlNumber,
        @JsonProperty("sequencialCompra") int sequence,
        @JsonProperty("numeroCompra") String number,
        @JsonProperty("anoCompra") int year,
        @JsonProperty("processo") String process,
        @JsonProperty("modalidadeNome") String modality,
        @JsonProperty("objetoCompra") String object,
        @JsonProperty("orgaoEntidade") PncpAgency agency,
        @JsonProperty("unidadeOrgao") PncpUnit unit,
        @JsonProperty("valorTotalHomologado") BigDecimal awardedValue,
        @JsonProperty("situacaoCompraNome") String situation,
        @JsonProperty("dataPublicacaoPncp") LocalDateTime publishedAt

) {

    private static final Set<String> CANCELLED = Set.of("Anulada", "Revogada");

    public boolean hasResult() {
        return awardedValue != null;
    }

    public boolean isCancelled() {
        return CANCELLED.contains(situation);
    }

    public String label() {
        return modality + " " + number + "/" + year;
    }

}
