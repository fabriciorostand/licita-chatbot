package com.chatbot.licitai.domains.biddingresult.pncp;

import com.chatbot.licitai.domains.bidding.BiddingEntity;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class PncpPurchaseMatcherTest {

    private final PncpPurchaseMatcher matcher = new PncpPurchaseMatcher();

    @Test
    void keepsTheSamePurchasePublishedByTwoSystems() {
        PncpPurchase first = purchase(24, "000005", "001361/2025");
        PncpPurchase second = purchase(62, "000005", "001361/2025");

        assertThat(matching("5", "001361/2025", first, purchase(16, "000004", "000122/2026"), second)).containsExactly(first, second);
    }

    @Test
    void findsByTheProcessWhenThePublishedNumberIsAnother() {
        PncpPurchase purchase = purchase(214, "153", "00200.014979/2025-11");

        assertThat(matching("90066", "00200.014979/2025", purchase, purchase(212, "152", "00200.000032/2026-04"))).containsExactly(purchase);
    }

    @Test
    void findsByTheNumberWhenTheProcessIsNotTheSame() {
        PncpPurchase purchase = purchase(9, "11", "27667");

        assertThat(matching("11", "CIASC 2026.05", purchase, purchase(10, "16", "27734"))).containsExactly(purchase);
    }

    @Test
    void usesTheNumberToSeparatePurchasesOfTheSameProcess() {
        PncpPurchase purchase = purchase(58, "90025", "00200.020685/2025");

        assertThat(matching("90025", "00200.020685/2025-10", purchase(53, "90024", "00200.020685/2025"), purchase)).containsExactly(purchase);
    }

    @Test
    void findsNothingWhenTheNumberBelongsToDifferentPurchases() {
        assertThat(matching("90001", null, purchase(59, "90001", "35014.1/2025"), purchase(62, "90001", "35014.2/2025"))).isEmpty();
    }

    @Test
    void joinsTheSameBiddingPublishedWithTwoNumbersAndKeepsTheOneWithResult() {
        PncpPurchase withoutResult = purchase(14, "7", "282");
        PncpPurchase withResult = awarded(13, "90007", "0282");

        assertThat(matcher.distinctIn(2026, List.of(withoutResult, withResult))).containsExactly(withResult);
        assertThat(matcher.distinctIn(2026, List.of(withResult, withoutResult))).containsExactly(withResult);
        assertThat(matcher.matching(asked("7", null), List.of(withResult))).containsExactly(withResult);
        assertThat(matcher.matching(asked("90007/2026", null), List.of(withoutResult))).containsExactly(withoutResult);
    }

    @Test
    void showsEveryBiddingWithTheNumberWhenTheProcessesAreDifferent() {
        PncpPurchase health = purchase(9, "000001", "017268/2024");
        PncpPurchase education = awarded(51, "000001", "022292/2024");

        assertThat(matcher.distinctIn(2026, List.of(health, education))).containsExactly(health, education);
        assertThat(matcher.distinctIn(2025, List.of(health, education))).isEmpty();
        assertThat(matcher.matching(asked("1", null), List.of(health, purchase(10, "000011", "019631/2024"), education))).containsExactly(health, education);
        assertThat(matcher.matching(asked("1", "022292/2024"), List.of(health, education))).containsExactly(education);
    }

    @Test
    void showsEveryBiddingOfTheProcessWhenTheNoticeHasAnotherNumber() {
        PncpPurchase valid = awarded(2856, "13", "058.00098241/2025-45");
        PncpPurchase annulled = purchase(3251, "16", "058.00098241/2025-45");
        PncpPurchase other = purchase(3290, "17", "058.00007297/2026-80");

        assertThat(matcher.matching(asked("90003", "058.00098241/2025-45"), List.of(valid, annulled, other))).containsExactly(valid, annulled);
        assertThat(matcher.matching(asked("90003", null), List.of(valid, annulled, other))).isEmpty();
        assertThat(matcher.distinctIn(2026, List.of(valid, annulled, other))).containsExactly(valid, annulled, other);
    }

    @Test
    void usesTheObjectOfTheNoticeToSeparateTheBiddingsOfTheSameProcess() {
        PncpPurchase valid = computers("13", "Aquisição de computadores, monitores e servidor", "Divulgada no PNCP");
        PncpPurchase annulled = computers("16", "Aquisição de Computadores, Monitores e Servidor", "Anulada");
        PncpPurchase other = computers("19", "Aquisição de 9 (nove) computadores desktop com placa gráfica dedicada", "Divulgada no PNCP");

        assertThat(matchingObject("Aquisição de Computadores, Monitores e Servidor", valid, annulled, other)).containsExactly(valid);
        assertThat(matchingObject("aquisição de 81 computadores c/ monitor, 19 monitores, 8 computadores c/ placa gráfica dedicada e 1 servidor",
                valid, annulled, other)).containsExactly(valid);
        assertThat(matchingObject("Aquisição de Computadores, Monitores e Servidor", annulled, other)).containsExactly(annulled);
    }

    @Test
    void findsNothingWhenTheObjectDoesNotSeparateTheBiddings() {
        PncpPurchase first = computers("13", "Aquisição de computadores", "Divulgada no PNCP");
        PncpPurchase second = computers("19", "Aquisição de computadores", "Divulgada no PNCP");
        PncpPurchase annulled = computers("20", "Aquisição de computadores", "Anulada");

        assertThat(matchingObject("Aquisição de computadores", first, second)).isEmpty();
        assertThat(matchingObject("Reforma da delegacia", first, annulled)).isEmpty();
        assertThat(matchingObject(null, first, annulled)).isEmpty();
    }

    @Test
    void showsTheMostSimilarObjectsFirst() {
        PncpPurchase cars = computers("1", "Locação de veículos", "Divulgada no PNCP");
        PncpPurchase onlyComputers = computers("2", "Aquisição de computadores", "Divulgada no PNCP");
        PncpPurchase both = computers("3", "Aquisição de computadores e monitores", "Divulgada no PNCP");
        PncpPurchase tires = computers("4", "Aquisição de pneus", "Divulgada no PNCP");
        List<PncpPurchase> purchases = List.of(cars, onlyComputers, both, tires);

        assertThat(matcher.matching(askedObject("aquisição de monitor e computador"), purchases)).containsExactly(both, onlyComputers);
        assertThat(matcher.matching(askedObject("aquisição de computadores"), purchases)).containsExactly(onlyComputers, both);
        assertThat(matcher.matching(askedObject("aquisição de notebooks"), purchases)).isEmpty();
        assertThat(matcher.matching(askedObject("de"), purchases)).isEmpty();
    }

    private AskedPurchase askedObject(String object) {
        return new AskedPurchase("27834977000160", null, "Pregão", null, null, object, 2026);
    }

    private List<PncpPurchase> matchingObject(String object, PncpPurchase... purchases) {
        BiddingEntity bidding = new BiddingEntity();
        bidding.setNumber("90003");
        bidding.setYear(2026);
        bidding.setProcessNumber("058.00098241/2025-45");
        bidding.setObject(object);

        return matcher.matching(bidding, List.of(purchases));
    }

    private PncpPurchase computers(String number, String object, String situation) {
        return new PncpPurchase("control-" + number, 1, number, 2026, "058.00098241/2025-45", "Pregão - Eletrônico", object,
                new PncpAgency("46377800000127", "SSP"), new PncpUnit("DENARC", "SP"), null, situation, null);
    }

    private AskedPurchase asked(String number, String process) {
        return new AskedPurchase("27834977000160", null, "Pregão", number, process, null, 2026);
    }

    private List<PncpPurchase> matching(String number, String process, PncpPurchase... purchases) {
        BiddingEntity bidding = new BiddingEntity();
        bidding.setNumber(number);
        bidding.setYear(2026);
        bidding.setProcessNumber(process);

        return matcher.matching(bidding, List.of(purchases));
    }

    private PncpPurchase purchase(int sequence, String number, String process) {
        return purchase(sequence, number, process, null);
    }

    private PncpPurchase awarded(int sequence, String number, String process) {
        return purchase(sequence, number, process, BigDecimal.TEN);
    }

    private PncpPurchase purchase(int sequence, String number, String process, BigDecimal awardedValue) {
        return new PncpPurchase("control-" + sequence, sequence, number, 2026, process, "Pregão - Eletrônico", "Mensageria",
                new PncpAgency("27834977000160", "SAAE"), new PncpUnit("SEDE", "ES"), awardedValue, "Divulgada no PNCP", null);
    }

}
