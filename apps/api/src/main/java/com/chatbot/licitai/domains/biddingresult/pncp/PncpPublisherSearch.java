package com.chatbot.licitai.domains.biddingresult.pncp;

import com.chatbot.licitai.domains.bidding.BiddingEntity;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Stream;

@Component
@RequiredArgsConstructor
public class PncpPublisherSearch {

    private final PncpAgencySearch pncpAgencySearch;
    private final PncpAgencyFinder pncpAgencyFinder;
    private final PncpCityAgencies pncpCityAgencies;
    private final PncpApi pncpApi;

    public Stream<PncpPublisher> publishersOf(BiddingEntity bidding) {
        return Stream.<Function<BiddingEntity, Stream<PncpPublisher>>>of(
                        this::withNoticeCnpj,
                        this::withNoticeUasg,
                        this::withAgencyName,
                        this::withOtherLevels,
                        this::withNoticeCity)
                .flatMap(publishers -> publishers.apply(bidding));
    }

    private Stream<PncpPublisher> withNoticeCnpj(BiddingEntity bidding) {
        return Stream.ofNullable(bidding.getAgencyCnpj())
                .flatMap(cnpj -> Stream.concat(
                        Stream.ofNullable(bidding.getUasg()).map(uasg -> PncpPublisher.ofUnit(cnpj, uasg)),
                        Stream.of(PncpPublisher.ofAgency(cnpj))));
    }

    private Stream<PncpPublisher> withNoticeUasg(BiddingEntity bidding) {
        return Stream.ofNullable(bidding.getUasg())
                .flatMap(uasg -> levelsOf(bidding)
                        .flatMap(level -> agenciesNamed(level, bidding.getAgencyState()))
                        .filter(agency -> hasUnit(agency, uasg))
                        .limit(1)
                        .map(agency -> PncpPublisher.ofUnit(agency.cnpj(), uasg)));
    }

    private Stream<PncpPublisher> withAgencyName(BiddingEntity bidding) {
        return pncpAgencySearch.cnpjOf(bidding.getAgencyName())
                .map(PncpPublisher::ofAgency)
                .stream();
    }

    private Stream<PncpPublisher> withOtherLevels(BiddingEntity bidding) {
        return levelsOf(bidding)
                .filter(level -> !level.equalsIgnoreCase(bidding.getAgencyName()))
                .map(pncpAgencySearch::cnpjOf)
                .flatMap(Optional::stream)
                .map(PncpPublisher::ofLevel);
    }

    private Stream<PncpPublisher> withNoticeCity(BiddingEntity bidding) {
        if (bidding.getAgencyCity() == null || bidding.getAgencyState() == null) {
            return Stream.empty();
        }

        List<String> names = Stream.concat(Stream.of(bidding.getAgencyName()), levelsOf(bidding))
                .distinct()
                .toList();

        return pncpCityAgencies.sameAs(names, bidding.getAgencyCity(), bidding.getAgencyState())
                .map(agency -> PncpPublisher.ofLevel(agency.cnpj()));
    }

    private Stream<String> levelsOf(BiddingEntity bidding) {
        return Stream.ofNullable(bidding.getAgencyLevels())
                .flatMap(List::stream);
    }

    private Stream<PncpAgency> agenciesNamed(String level, String state) {
        FoundAgencies found = pncpAgencyFinder.find(new AskedAgency(level, null, state));

        return Stream.concat(found.sameName().stream(), found.similarName().stream())
                .map(LocatedAgency::agency);
    }

    private boolean hasUnit(PncpAgency agency, String uasg) {
        return pncpApi.unitsOf(agency.cnpj()).stream()
                .anyMatch(unit -> uasg.equals(unit.code()));
    }

}
