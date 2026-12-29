package com.chatbot.licitai.evals;

import com.chatbot.licitai.domains.biddingresult.pncp.PncpAgency;
import com.chatbot.licitai.domains.biddingresult.pncp.PncpAgencyUnit;
import com.chatbot.licitai.domains.biddingresult.pncp.PncpApi;
import com.chatbot.licitai.domains.biddingresult.pncp.PncpItem;
import com.chatbot.licitai.domains.biddingresult.pncp.PncpItemResult;
import com.chatbot.licitai.domains.biddingresult.pncp.PncpModality;
import com.chatbot.licitai.domains.biddingresult.pncp.PncpPurchase;
import com.chatbot.licitai.domains.biddingresult.pncp.PncpPurchasePage;
import com.chatbot.licitai.domains.biddingresult.pncp.PortalName;
import com.chatbot.licitai.evals.RecordedPncp.RecordedPurchases;
import org.springframework.web.client.ResourceAccessException;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentSkipListSet;

class RecordedPncpApi implements PncpApi {

    private static final int AGENCIES_PER_PAGE = 10;

    private final Set<String> notRecorded = new ConcurrentSkipListSet<>();

    private final RecordedPncp recorded;

    RecordedPncpApi(RecordedPncp recorded) {
        this.recorded = recorded;
    }

    Set<String> takeNotRecorded() {
        Set<String> taken = Set.copyOf(notRecorded);
        notRecorded.clear();

        return taken;
    }

    Optional<PncpPurchase> purchaseNumbered(String controlNumber) {
        return recorded.purchases()
                .stream()
                .flatMap(purchases -> purchases.published().stream())
                .filter(purchase -> purchase.controlNumber().equals(controlNumber))
                .findFirst();
    }

    @Override
    public List<PncpAgency> agenciesNamed(String name, int page) {
        String excerpt = recorded.agencies()
                .keySet()
                .stream()
                .filter(name::contains)
                .max(Comparator.comparingInt(String::length))
                .orElseThrow(() -> unavailable("órgãos com " + name));

        return recorded.agencies()
                .get(excerpt)
                .stream()
                .filter(agency -> PortalName.of(agency.name()).text().contains(name))
                .skip((long) (page - 1) * AGENCIES_PER_PAGE)
                .limit(AGENCIES_PER_PAGE)
                .toList();
    }

    @Override
    public List<PncpAgencyUnit> unitsOf(String cnpj) {
        return Optional.ofNullable(recorded.units().get(cnpj))
                .orElseThrow(() -> unavailable("unidades de " + cnpj));
    }

    @Override
    public List<PncpModality> modalities() {
        return recorded.modalities();
    }

    @Override
    public Optional<PncpPurchasePage> purchasesOf(String cnpj, String unit, int modality, LocalDate start, LocalDate end, int page, int size) {
        List<PncpPurchase> purchases = recorded.purchases()
                .stream()
                .filter(found -> found.cnpj().equals(cnpj) && Objects.equals(found.unit(), unit) && found.modality() == modality)
                .filter(found -> start.getYear() == recorded.year())
                .findFirst()
                .map(RecordedPurchases::published)
                .orElseThrow(() -> unavailable("certames de " + cnpj + ", unidade " + unit + ", modalidade " + modality + ", " + start.getYear()));

        return Optional.of(new PncpPurchasePage(purchases.stream()
                .filter(purchase -> isBetween(purchase.publishedAt().toLocalDate(), start, end))
                .toList(), 0));
    }

    @Override
    public PncpPurchase purchaseOf(String cnpj, int year, int sequence) {
        throw new UnsupportedOperationException();
    }

    @Override
    public List<PncpItem> itemsOf(String cnpj, int year, int sequence, int page, int size) {
        throw new UnsupportedOperationException();
    }

    @Override
    public List<PncpItemResult> resultsOf(String cnpj, int year, int sequence, int item) {
        throw new UnsupportedOperationException();
    }

    private boolean isBetween(LocalDate date, LocalDate start, LocalDate end) {
        return !date.isBefore(start) && !date.isAfter(end);
    }

    private ResourceAccessException unavailable(String query) {
        notRecorded.add(query);

        return new ResourceAccessException("Not recorded: " + query);
    }

}
