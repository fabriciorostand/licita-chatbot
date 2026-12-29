package com.chatbot.licitai.domains.biddingresult.subagent;

import com.chatbot.licitai.domains.bidding.BiddingEntity;
import com.chatbot.licitai.domains.biddingresult.BiddingOutcome;
import com.chatbot.licitai.domains.biddingresult.BiddingOutcomeDescription;
import com.chatbot.licitai.domains.biddingresult.OutcomeStatus;
import com.chatbot.licitai.domains.biddingresult.pncp.AskedAgency;
import com.chatbot.licitai.domains.biddingresult.pncp.FoundAgencies;
import com.chatbot.licitai.domains.biddingresult.pncp.FoundPurchases;
import com.chatbot.licitai.domains.biddingresult.pncp.LocatedAgency;
import com.chatbot.licitai.domains.biddingresult.pncp.PncpAgency;
import com.chatbot.licitai.domains.biddingresult.pncp.PncpAgencyFinder;
import com.chatbot.licitai.domains.biddingresult.pncp.PncpCity;
import com.chatbot.licitai.domains.biddingresult.pncp.PncpPurchase;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Component
@RequiredArgsConstructor
public class PncpSubagentDescription {

    private static final int MAX_AGENCIES = 10;
    private static final int MAX_CITIES = 3;
    private static final int MAX_PURCHASES = 30;
    private static final String CUT_LIST = "Há órgãos demais com esse trecho, e a lista foi cortada antes do fim: "
            + "o órgão pode existir e não ter aparecido. Use um trecho maior do nome.";
    private static final String UNIDENTIFIED = "Nenhum certame identificado com o que foi informado.";
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final PncpAgencyFinder pncpAgencyFinder;
    private final BiddingOutcomeDescription biddingOutcomeDescription;

    public String describe(AskedAgency asked, FoundAgencies found) {
        if (found.isEmpty() && found.hasMore()) {
            return CUT_LIST;
        }

        if (found.isEmpty()) {
            return "Nenhum órgão tem esse trecho exato no nome. Tente um trecho menor e característico do mesmo nome, "
                    + "com a cidade e o estado nos campos próprios, se o pedido informou.";
        }

        return Stream.of(
                        warningAbout(asked, found.sameName()),
                        listOf("Órgãos com esse nome:", found.sameName()),
                        listOf("Outros órgãos, com nome parecido:", found.similarName()),
                        found.hasMore() ? CUT_LIST : "")
                .filter(text -> !text.isEmpty())
                .collect(Collectors.joining("\n\n"));
    }

    public String describe(FoundPurchases found) {
        if (found.isEmpty()) {
            return "Nenhum certame publicado com esse órgão, essa modalidade e esse ano, nem com essa UASG, se ela foi informada.";
        }

        if (!found.matching().isEmpty()) {
            return "Certames encontrados:\n" + listOf(found.matching());
        }

        if (!found.similar().isEmpty()) {
            return UNIDENTIFIED + " Estes têm o objeto parecido, começando pelo mais parecido:\n" + listOf(found.similar());
        }

        int others = found.others().size();

        if (others > MAX_PURCHASES) {
            return UNIDENTIFIED + " O órgão publicou " + others
                    + " no ano, e a lista é grande demais para mostrar. A UASG, o número, o processo ou outras palavras do objeto ajudam a achar o certo.";
        }

        return UNIDENTIFIED + " Estes são os publicados no ano:\n" + listOf(found.others());
    }

    private String listOf(List<PncpPurchase> purchases) {
        String list = purchases.stream()
                .limit(MAX_PURCHASES)
                .map(this::describe)
                .collect(Collectors.joining("\n"));
        int hidden = purchases.size() - MAX_PURCHASES;

        return list + (hidden > 0 ? "\n- e mais " + hidden : "");
    }

    public String describe(String pncpNumber, String warning, BiddingOutcome outcome) {
        String notice = warning == null || warning.isBlank() ? "" : "\nAviso: " + warning;

        return headerOf(pncpNumber, outcome) + notice + "\n\n" + biddingOutcomeDescription.describe(outcome);
    }

    private String headerOf(String pncpNumber, BiddingOutcome outcome) {
        if (outcome.isPublished()) {
            BiddingEntity bidding = outcome.bidding();

            return header(new PncpAgency(bidding.getAgencyCnpj(), bidding.getAgencyName()), bidding.description(), pncpNumber);
        }

        if (outcome.status() == OutcomeStatus.WITHOUT_WINNER) {
            PncpPurchase purchase = outcome.purchases().get(0);

            return header(purchase.agency(), purchase.label() + " - " + purchase.object(), pncpNumber);
        }

        return "Certame: PNCP " + pncpNumber;
    }

    private String header(PncpAgency agency, String bidding, String pncpNumber) {
        return "Órgão consultado: " + describe(pncpAgencyFinder.locate(agency))
                + "\nCertame: " + bidding + ", PNCP " + pncpNumber;
    }

    private String warningAbout(AskedAgency asked, List<LocatedAgency> sameName) {
        boolean foundInState = sameName.stream()
                .anyMatch(agency -> agency.isIn(asked.state()));

        if (!asked.hasState() || sameName.isEmpty() || foundInState) {
            return "";
        }

        return "Nenhum órgão com esse nome foi confirmado em " + asked.state() + ".";
    }

    private String listOf(String title, List<LocatedAgency> agencies) {
        if (agencies.isEmpty()) {
            return "";
        }

        String list = agencies.stream()
                .limit(MAX_AGENCIES)
                .map(agency -> "- " + describe(agency))
                .collect(Collectors.joining("\n"));
        int hidden = agencies.size() - MAX_AGENCIES;

        return title + "\n" + list + (hidden > 0 ? "\n- e mais " + hidden : "");
    }

    private String describe(LocatedAgency located) {
        return located.agency().name() + ", CNPJ " + located.agency().cnpj() + ", " + citiesOf(located.cities());
    }

    private String citiesOf(List<PncpCity> cities) {
        if (cities.isEmpty()) {
            return "cidade não localizada";
        }

        String list = cities.stream()
                .limit(MAX_CITIES)
                .map(PncpCity::label)
                .collect(Collectors.joining(", "));

        return cities.size() > MAX_CITIES ? list + " e outras" : list;
    }

    private String describe(PncpPurchase purchase) {
        return "- " + purchase.label()
                + ", processo " + purchase.process()
                + ", unidade " + purchase.unit().name()
                + ", situação " + purchase.situation()
                + ", publicado em " + purchase.publishedAt().format(DATE)
                + ", " + (purchase.hasResult() ? "com resultado" : "sem resultado")
                + ", PNCP " + purchase.controlNumber() + ": " + purchase.object();
    }

}
