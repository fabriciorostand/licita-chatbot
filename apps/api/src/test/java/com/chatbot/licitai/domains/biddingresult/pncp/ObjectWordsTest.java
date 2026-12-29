package com.chatbot.licitai.domains.biddingresult.pncp;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ObjectWordsTest {

    @Test
    void ignoresAccentsCaseOrderAndPlural() {
        assertThat(shareOf("SERVIDOR e computador", "Aquisição de Computadores, Monitores e Servidor")).isEqualTo(1);
    }

    @Test
    void measuresHowMuchOfTheObjectIsInTheOther() {
        assertThat(shareOf("computadores e canetas", "Aquisição de computadores")).isEqualTo(0.5);
        assertThat(shareOf("canetas", "Aquisição de computadores")).isZero();
        assertThat(shareOf("de", "Aquisição de computadores")).isZero();
    }

    private double shareOf(String object, String other) {
        return ObjectWords.of(object).shareIn(ObjectWords.of(other));
    }

}
