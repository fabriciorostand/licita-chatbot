package com.chatbot.licitai.domains.biddingresult.pncp;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

class CnpjTest {

    @ParameterizedTest
    @CsvSource({
            "46374500004424, 46374500000194",
            "51174001000274, 51174001000193",
            "15126437000305, 15126437000143",
            "46377800000127, 46377800000127"
    })
    void findsTheHeadOffice(String cnpj, String headOffice) {
        assertThat(new Cnpj(cnpj).headOffice().text()).isEqualTo(headOffice);
    }

}
