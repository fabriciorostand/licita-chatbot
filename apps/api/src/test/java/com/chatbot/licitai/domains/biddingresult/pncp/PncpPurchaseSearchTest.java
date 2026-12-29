package com.chatbot.licitai.domains.biddingresult.pncp;

import com.chatbot.licitai.domains.bidding.BiddingEntity;
import com.chatbot.licitai.domains.uploadedfile.identification.IdentificationModel;
import com.chatbot.licitai.exceptions.FileIdentificationException;
import com.chatbot.licitai.exceptions.InPersonBiddingsUnavailableException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.web.client.ResourceAccessException;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PncpPurchaseSearchTest {

    private static final String CNPJ = "27834977000160";
    private static final PncpPurchase PURCHASE = new PncpPurchase("control", 24, "000005", 2026, "001361/2025",
            "Pregão - Eletrônico", "Mensageria", new PncpAgency(CNPJ, "SAAE"), new PncpUnit("SEDE", "ES"), null, "Divulgada no PNCP", null);

    private final PncpApi pncpApi = mock(PncpApi.class);
    private final Clock clock = Clock.fixed(Instant.parse("2026-04-20T15:00:00Z"), ZoneId.of("America/Sao_Paulo"));
    private final IdentificationModel identificationModel = mock(IdentificationModel.class);
    private final PncpAgencyFinder agencyFinder = new PncpAgencyFinder(pncpApi);
    private final PncpPublisherSearch publisherSearch = new PncpPublisherSearch(new PncpAgencySearch(pncpApi), agencyFinder,
            new PncpCityAgencies(agencyFinder, identificationModel), pncpApi);
    private final PncpPurchaseSearch search = new PncpPurchaseSearch(pncpApi, publisherSearch, new PncpPurchaseMatcher(), clock);

    @BeforeEach
    void listsTheModalities() {
        when(pncpApi.modalities()).thenReturn(List.of(
                new PncpModality(6, "Pregão - Eletrônico"),
                new PncpModality(7, "Pregão - Presencial"),
                new PncpModality(18, "Pregão – Eletrônico Internacional ")
        ));
        when(pncpApi.purchasesOf(anyString(), any(), anyInt(), any(), any(), anyInt(), anyInt())).thenReturn(Optional.empty());
    }

    @Test
    void searchesEveryPageAroundTheSession() {
        LocalDate start = LocalDate.of(2026, 2, 8);
        LocalDate today = LocalDate.of(2026, 4, 20);
        when(pncpApi.purchasesOf(CNPJ, null, 6, start, today, 1, 50)).thenReturn(Optional.of(new PncpPurchasePage(List.of(), 1)));
        when(pncpApi.purchasesOf(CNPJ, null, 6, start, today, 2, 50)).thenReturn(Optional.of(new PncpPurchasePage(List.of(PURCHASE), 0)));

        assertThat(search.find(bidding(CNPJ))).containsExactly(PURCHASE);
        verify(pncpApi, never()).purchasesOf(anyString(), any(), eq(18), any(), any(), anyInt(), anyInt());
    }

    @Test
    void searchesOlderPublicationsWhenTheSessionWasPostponed() {
        when(pncpApi.purchasesOf(CNPJ, null, 6, LocalDate.of(2025, 4, 9), LocalDate.of(2026, 2, 7), 1, 50))
                .thenReturn(Optional.of(new PncpPurchasePage(List.of(PURCHASE), 0)));

        assertThat(search.find(bidding(CNPJ))).containsExactly(PURCHASE);
    }

    @Test
    void findsTheHeadOfficeByTheNameWhenTheNoticeHasNoCnpj() {
        when(pncpApi.agenciesNamed("SERVICO AUTONOMO DE AGUA E ESGOTO DE LINHARES", 1))
                .thenReturn(List.of(new PncpAgency("27834977000240", "SAAE"), new PncpAgency(CNPJ, "SAAE")));
        when(pncpApi.purchasesOf(CNPJ, null, 6, LocalDate.of(2026, 2, 8), LocalDate.of(2026, 4, 20), 1, 50))
                .thenReturn(Optional.of(new PncpPurchasePage(List.of(PURCHASE), 0)));

        assertThat(search.find(bidding(null))).containsExactly(PURCHASE);
    }

    @Test
    void findsNothingWhenTheNameBelongsToMoreThanOneAgency() {
        when(pncpApi.agenciesNamed(anyString(), eq(1)))
                .thenReturn(List.of(new PncpAgency("11111111000111", "SAAE"), new PncpAgency(CNPJ, "SAAE")));

        assertThat(search.find(bidding(null))).isEmpty();
        verify(pncpApi, never()).purchasesOf(anyString(), any(), anyInt(), any(), any(), anyInt(), anyInt());
    }

    @Test
    void searchesTheAskedNumberInEveryQuarterOfItsYear() {
        when(pncpApi.purchasesOf(CNPJ, null, 6, LocalDate.of(2026, 4, 1), LocalDate.of(2026, 6, 30), 1, 50))
                .thenReturn(Optional.of(new PncpPurchasePage(List.of(PURCHASE), 0)));

        assertThat(search.find(asked("Pregão", "5", 2026)).matching()).containsExactly(PURCHASE);
        verify(pncpApi, never()).purchasesOf(anyString(), any(), eq(7), any(), any(), anyInt(), anyInt());
        verify(pncpApi, never()).purchasesOf(anyString(), any(), anyInt(), eq(LocalDate.of(2026, 7, 1)), any(), anyInt(), anyInt());
    }

    @Test
    void searchesTheWholeYearBecauseANumberCanRepeatInAnotherQuarter() {
        PncpPurchase repeated = new PncpPurchase("other", 9, "000005", 2026, "000122/2026", "Pregão - Eletrônico", "Limpeza",
                new PncpAgency(CNPJ, "SAAE"), new PncpUnit("SAUDE", "ES"), null, "Divulgada no PNCP", null);
        when(pncpApi.purchasesOf(CNPJ, null, 6, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 3, 31), 1, 50))
                .thenReturn(Optional.of(new PncpPurchasePage(List.of(repeated), 0)));
        when(pncpApi.purchasesOf(CNPJ, null, 6, LocalDate.of(2026, 4, 1), LocalDate.of(2026, 6, 30), 1, 50))
                .thenReturn(Optional.of(new PncpPurchasePage(List.of(PURCHASE), 0)));

        assertThat(search.find(asked("Pregão", "5", 2026)).matching()).containsExactly(repeated, PURCHASE);
        assertThat(search.find(asked("Pregão", "500", 2026)).matching()).isEmpty();
    }

    @Test
    void searchesTheInPersonBiddingsMonthByMonth() {
        when(pncpApi.purchasesOf(CNPJ, null, 7, LocalDate.of(2026, 2, 1), LocalDate.of(2026, 2, 28), 1, 50))
                .thenReturn(Optional.of(new PncpPurchasePage(List.of(PURCHASE), 0)));

        assertThat(search.find(asked("Pregão Presencial", "5", 2026)).matching()).containsExactly(PURCHASE);
        verify(pncpApi, times(4)).purchasesOf(eq(CNPJ), any(), eq(7), any(), any(), eq(1), eq(50));
        verify(pncpApi, never()).purchasesOf(anyString(), any(), eq(6), any(), any(), anyInt(), anyInt());
    }

    @Test
    void searchesTheInPersonBiddingOfAnUploadedNoticeMonthByMonth() {
        BiddingEntity bidding = bidding(CNPJ);
        bidding.setModality("Pregão Presencial");
        when(pncpApi.purchasesOf(CNPJ, null, 7, LocalDate.of(2026, 4, 8), LocalDate.of(2026, 4, 20), 1, 50))
                .thenReturn(Optional.of(new PncpPurchasePage(List.of(PURCHASE), 0)));

        assertThat(search.find(bidding)).containsExactly(PURCHASE);
        verify(pncpApi).purchasesOf(CNPJ, null, 7, LocalDate.of(2026, 2, 8), LocalDate.of(2026, 3, 7), 1, 50);
    }

    @Test
    void looksForTheInPersonBiddingsOnlyAfterAllTheOthers() {
        search.find(asked("Pregão", "500", 2026));

        InOrder order = inOrder(pncpApi);
        order.verify(pncpApi, times(2)).purchasesOf(anyString(), any(), eq(6), any(), any(), anyInt(), anyInt());
        order.verify(pncpApi, times(2)).purchasesOf(anyString(), any(), eq(18), any(), any(), anyInt(), anyInt());
        order.verify(pncpApi, times(4)).purchasesOf(anyString(), any(), eq(7), any(), any(), anyInt(), anyInt());
    }

    @Test
    void tellsWhenOnlyTheInPersonBiddingsCouldNotBeListed() {
        when(pncpApi.purchasesOf(anyString(), any(), eq(7), any(), any(), anyInt(), anyInt())).thenThrow(new ResourceAccessException("timeout"));

        assertThatThrownBy(() -> search.find(asked("Pregão", "500", 2026))).isInstanceOf(InPersonBiddingsUnavailableException.class);
        assertThatThrownBy(() -> search.find(asked("Pregão Presencial", "500", 2026))).isInstanceOf(ResourceAccessException.class);
    }

    @Test
    void doesNotSendAllTheMonthsToThePortalAtOnce() {
        AtomicInteger running = new AtomicInteger();
        AtomicInteger mostAtOnce = new AtomicInteger();
        when(pncpApi.purchasesOf(anyString(), any(), eq(7), any(), any(), anyInt(), anyInt())).thenAnswer(invocation -> {
            mostAtOnce.accumulateAndGet(running.incrementAndGet(), Math::max);
            Thread.sleep(50);
            running.decrementAndGet();

            return Optional.empty();
        });

        search.find(asked("Pregão Presencial", "5", 2025));

        assertThat(mostAtOnce.get()).isBetween(2, 4);
        verify(pncpApi, times(12)).purchasesOf(anyString(), any(), eq(7), any(), any(), anyInt(), anyInt());
    }

    @Test
    void searchesOnlyTheAskedUnit() {
        when(pncpApi.purchasesOf(CNPJ, "180129", 6, LocalDate.of(2026, 4, 1), LocalDate.of(2026, 6, 30), 1, 50))
                .thenReturn(Optional.of(new PncpPurchasePage(List.of(PURCHASE), 0)));

        assertThat(search.find(new AskedPurchase(CNPJ, "180129", "Pregão Eletrônico", null, "001361/2025", null, 2026)).matching())
                .containsExactly(PURCHASE);
        verify(pncpApi, never()).purchasesOf(anyString(), isNull(), anyInt(), any(), any(), anyInt(), anyInt());
    }

    @Test
    void showsWhatTheAgencyPublishedWhenNothingMatches() {
        when(pncpApi.purchasesOf(CNPJ, null, 6, LocalDate.of(2026, 4, 1), LocalDate.of(2026, 6, 30), 1, 50))
                .thenReturn(Optional.of(new PncpPurchasePage(List.of(PURCHASE), 0)));

        assertThat(search.find(asked("Pregão", "90003", 2026))).isEqualTo(FoundPurchases.others(List.of(PURCHASE)));
        assertThat(search.find(asked("Pregão", "5", 2026))).isEqualTo(FoundPurchases.matching(List.of(PURCHASE)));
        assertThat(search.find(asked("Pregão Eletrônico", " ", 2026)).others()).containsExactly(PURCHASE);
    }

    @Test
    void searchesByTheObjectAloneOrWhenTheNumberIsAnother() {
        when(pncpApi.purchasesOf(CNPJ, null, 6, LocalDate.of(2026, 4, 1), LocalDate.of(2026, 6, 30), 1, 50))
                .thenReturn(Optional.of(new PncpPurchasePage(List.of(PURCHASE), 0)));

        assertThat(search.find(askedObject(null, "mensageria"))).isEqualTo(FoundPurchases.matching(List.of(PURCHASE)));
        verify(pncpApi, never()).purchasesOf(anyString(), any(), eq(7), any(), any(), anyInt(), anyInt());
        assertThat(search.find(askedObject("90003", "mensageria"))).isEqualTo(FoundPurchases.similar(List.of(PURCHASE)));
        assertThat(search.find(askedObject(null, "limpeza"))).isEqualTo(FoundPurchases.others(List.of(PURCHASE)));
    }

    @Test
    void findsTheAgencyOfTheNoticeByTheLevelThatHasItsUasg() {
        register("POLICIA CIVIL DO ESTADO DE SAO PAULO", new PncpAgency("04236548000196", "POLICIA CIVIL DO ESTADO DE SAO PAULO"));
        register("SECRETARIA DA SEGURANCA PUBLICA",
                new PncpAgency("13937149000143", "SECRETARIA DA SEGURANCA PUBLICA"),
                new PncpAgency("46377800000127", "SAO PAULO SECRETARIA DA SEGURANCA PUBLICA"));
        when(pncpApi.unitsOf("13937149000143")).thenReturn(List.of(unit("1", "SP")));
        when(pncpApi.unitsOf("46377800000127")).thenReturn(List.of(unit("990014", "SP"), unit("180129", "SP")));
        when(pncpApi.purchasesOf("46377800000127", "180129", 6, LocalDate.of(2026, 2, 8), LocalDate.of(2026, 4, 20), 1, 50))
                .thenReturn(Optional.of(new PncpPurchasePage(List.of(PURCHASE), 0)));

        assertThat(search.find(policeNotice())).containsExactly(PURCHASE);
        verify(pncpApi, never()).purchasesOf(eq("46377800000127"), isNull(), anyInt(), any(), any(), anyInt(), anyInt());
        verify(pncpApi, never()).purchasesOf(eq("04236548000196"), any(), anyInt(), any(), any(), anyInt(), anyInt());
    }

    @Test
    void acceptsAnotherLevelWithoutTheUasgOnlyWhenTheProcessIsTheSame() {
        register("SECRETARIA DA SEGURANCA PUBLICA", new PncpAgency("46377800000127", "SECRETARIA DA SEGURANCA PUBLICA"));
        when(pncpApi.purchasesOf("46377800000127", null, 6, LocalDate.of(2026, 2, 8), LocalDate.of(2026, 4, 20), 1, 50))
                .thenReturn(Optional.of(new PncpPurchasePage(List.of(PURCHASE), 0)));
        BiddingEntity sameProcess = policeNotice();
        sameProcess.setUasg(null);
        BiddingEntity sameNumber = policeNotice();
        sameNumber.setUasg(null);
        sameNumber.setProcessNumber("999999/2025");

        assertThat(search.find(sameProcess)).containsExactly(PURCHASE);
        assertThat(search.find(sameNumber)).isEmpty();
    }

    @Test
    void searchesTheUnitBeforeTheWholeAgencyOfTheNoticeCnpj() {
        when(pncpApi.purchasesOf(CNPJ, "443033", 6, LocalDate.of(2026, 2, 8), LocalDate.of(2026, 4, 20), 1, 50))
                .thenReturn(Optional.of(new PncpPurchasePage(List.of(PURCHASE), 0)));
        BiddingEntity bidding = bidding(CNPJ);
        bidding.setUasg("443033");

        assertThat(search.find(bidding)).containsExactly(PURCHASE);
        verify(pncpApi, never()).purchasesOf(anyString(), isNull(), anyInt(), any(), any(), anyInt(), anyInt());
        verify(pncpApi, never()).agenciesNamed(anyString(), anyInt());
    }

    @Test
    void findsTheAgencyRegisteredWithAnotherNameByItsCity() {
        registerCity();
        when(identificationModel.findRegisteredAgency("Prefeitura Municipal de Viana", "1. MUNICIPIO DE VIANA\n2. FUNDO DE SAUDE DE VIANA")).thenReturn(1);
        when(pncpApi.purchasesOf("27165547000101", null, 6, LocalDate.of(2026, 2, 8), LocalDate.of(2026, 4, 20), 1, 50))
                .thenReturn(Optional.of(new PncpPurchasePage(List.of(PURCHASE), 0)));
        BiddingEntity sameNumber = cityHallNotice();
        sameNumber.setProcessNumber("999999/2025");

        assertThat(search.find(cityHallNotice())).containsExactly(PURCHASE);
        assertThat(search.find(sameNumber)).isEmpty();
        verify(pncpApi, never()).unitsOf("11111111000111");
        verify(pncpApi, never()).purchasesOf(eq("06439988000176"), any(), anyInt(), any(), any(), anyInt(), anyInt());
    }

    @Test
    void findsNothingByTheCityWhenTheModelDoesNotRecognizeTheAgency() {
        registerCity();
        when(identificationModel.findRegisteredAgency(any(), any()))
                .thenReturn(0, 3)
                .thenThrow(new FileIdentificationException("falhou", null));

        assertThat(search.find(cityHallNotice())).isEmpty();
        assertThat(search.find(cityHallNotice())).isEmpty();
        assertThat(search.find(cityHallNotice())).isEmpty();
        verify(pncpApi, never()).purchasesOf(anyString(), any(), anyInt(), any(), any(), anyInt(), anyInt());
    }

    private void registerCity() {
        register("VIANA",
                new PncpAgency("11111111000111", "FUNDO DE SAUDE DE VIANA"),
                new PncpAgency("06439988000176", "MUNICIPIO DE VIANA"),
                new PncpAgency("27165547000101", "MUNICIPIO DE VIANA"));
        when(pncpApi.unitsOf("06439988000176")).thenReturn(List.of(unit("1", "MA")));
        when(pncpApi.unitsOf("27165547000101")).thenReturn(List.of(unit("1", "ES")));
    }

    private BiddingEntity cityHallNotice() {
        BiddingEntity bidding = bidding(null);
        bidding.setAgencyName("Prefeitura Municipal de Viana");
        bidding.setAgencyLevels(List.of("Prefeitura Municipal de Viana"));
        bidding.setAgencyCity("Viana");
        bidding.setAgencyState("ES");

        return bidding;
    }

    private BiddingEntity policeNotice() {
        BiddingEntity bidding = bidding(null);
        bidding.setAgencyName("Polícia Civil do Estado de São Paulo");
        bidding.setAgencyLevels(List.of("Secretaria da Segurança Pública", "Polícia Civil do Estado de São Paulo", "DENARC"));
        bidding.setAgencyState("SP");
        bidding.setUasg("180129");

        return bidding;
    }

    private void register(String name, PncpAgency... agencies) {
        when(pncpApi.agenciesNamed(name, 1)).thenReturn(List.of(agencies));
    }

    private PncpAgencyUnit unit(String code, String state) {
        return new PncpAgencyUnit(code, new PncpCity("São Paulo", new PncpState(state)));
    }

    private AskedPurchase askedObject(String number, String object) {
        return new AskedPurchase(CNPJ, null, "Pregão", number, null, object, 2026);
    }

    private AskedPurchase asked(String modality, String number, int year) {
        return new AskedPurchase(CNPJ, "", modality, number, null, null, year);
    }

    private BiddingEntity bidding(String cnpj) {
        BiddingEntity bidding = new BiddingEntity();
        bidding.setAgencyName("Serviço Autônomo de Água e Esgoto de Linhares-ES");
        bidding.setAgencyCnpj(cnpj);
        bidding.setModality("Pregão Eletrônico");
        bidding.setNumber("5");
        bidding.setYear(2026);
        bidding.setProcessNumber("001361/2025");
        bidding.setSessionAt(Instant.parse("2026-04-09T11:00:00Z"));

        return bidding;
    }

}
