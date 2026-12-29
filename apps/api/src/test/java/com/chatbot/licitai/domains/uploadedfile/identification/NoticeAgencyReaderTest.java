package com.chatbot.licitai.domains.uploadedfile.identification;

import com.chatbot.licitai.domains.bidding.NoticeAgency;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class NoticeAgencyReaderTest {

    private final IdentificationModel identificationModel = mock(IdentificationModel.class);
    private final NoticeAgencyReader reader = new NoticeAgencyReader(identificationModel);

    @BeforeEach
    void findsNoLocation() {
        when(identificationModel.findAgencyLocation(any(), any())).thenReturn(new AgencyLocation("", ""));
    }

    @Test
    void findsTheUasgHoweverItIsWritten() {
        assertThat(uasgIn("CONTRATANTE (UASG)\n180129\nOBJETO")).isEqualTo("180129");
        assertThat(uasgIn("PREGÃO ELETRÔNICO Nº 90066/2026 – UASG 020001")).isEqualTo("020001");
        assertThat(uasgIn("UASG Editado por Atualizado em\n21/2026 443033-FINANÇAS\nda tabela a seguir. UASG 443033")).isEqualTo("443033");
        assertThat(uasgIn("UASG: 443033, com a participante UASG 160001")).isEqualTo("443033");
    }

    @ParameterizedTest
    @ValueSource(strings = {"Pregão 90003/2026", "UASG não informada", "UASG 1801291", "Processo 180129"})
    void leavesTheUasgEmptyWhenThePagesDoNotTellIt(String page) {
        assertThat(uasgIn(page)).isNull();
    }

    @Test
    void looksForTheUasgOnlyInTheFirstPages() {
        assertThat(uasgIn("1", "2", "3", "4", "UASG 180129")).isEqualTo("180129");
        assertThat(uasgIn("1", "2", "3", "4", "5", "UASG 180129")).isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "São Paulo", "sp"})
    void keepsOnlyTheAbbreviationOfTheState(String state) {
        when(identificationModel.findAgencyLocation(any(), any())).thenReturn(new AgencyLocation("Linhares", state));

        assertThat(read("Órgão", "Edital")).isEqualTo(new NoticeAgency(List.of(), "Linhares", null, null));
    }

    @Test
    void doesNotAskAboutAnAgencyThatWasNotRead() {
        assertThat(read("", "UASG 180129")).isEqualTo(new NoticeAgency(List.of(), null, null, "180129"));
        verify(identificationModel, never()).findAgencyLocation(any(), any());
    }

    private String uasgIn(String... pages) {
        return read("Órgão", pages).uasg();
    }

    private NoticeAgency read(String agencyName, String... pages) {
        return reader.read(agencyName, "Edital", List.of(pages));
    }

}
