package com.chatbot.licitai.domains.biddingresult.pncp;

import com.chatbot.licitai.domains.uploadedfile.identification.IdentificationModel;
import com.chatbot.licitai.exceptions.FileIdentificationException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

@Slf4j
@Component
@RequiredArgsConstructor
public class PncpCityAgencies {

    private static final Comparator<String> SHORTEST_FIRST = Comparator.<String>comparingInt(name -> name.split("\\s+").length)
            .thenComparing(Comparator.naturalOrder());

    private final PncpAgencyFinder pncpAgencyFinder;
    private final IdentificationModel identificationModel;

    public Stream<PncpAgency> sameAs(List<String> agencyNames, String city, String state) {
        List<PncpAgency> agencies = pncpAgencyFinder.agenciesWith(city);
        List<String> registeredNames = agencies.stream()
                .map(PncpAgency::name)
                .distinct()
                .sorted(SHORTEST_FIRST)
                .toList();

        return agencyNames.stream()
                .flatMap(agencyName -> registeredNameOf(agencyName, registeredNames))
                .distinct()
                .flatMap(name -> pncpAgencyFinder.publishersIn(state, named(name, agencies)).stream());
    }

    private Stream<String> registeredNameOf(String agencyName, List<String> registeredNames) {
        if (registeredNames.isEmpty()) {
            return Stream.empty();
        }

        try {
            int number = identificationModel.findRegisteredAgency(agencyName, listOf(registeredNames));

            return number > 0 && number <= registeredNames.size() ? Stream.of(registeredNames.get(number - 1)) : Stream.empty();
        } catch (FileIdentificationException exception) {
            log.warn("The model did not tell which registered agency is {}", agencyName, exception);

            return Stream.empty();
        }
    }

    private List<PncpAgency> named(String name, List<PncpAgency> agencies) {
        return agencies.stream()
                .filter(agency -> agency.name().equals(name))
                .toList();
    }

    private String listOf(List<String> names) {
        return IntStream.range(0, names.size())
                .mapToObj(position -> position + 1 + ". " + names.get(position))
                .collect(Collectors.joining("\n"));
    }

}
