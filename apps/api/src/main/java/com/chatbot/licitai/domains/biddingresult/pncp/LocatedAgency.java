package com.chatbot.licitai.domains.biddingresult.pncp;

import java.util.List;

public record LocatedAgency(PncpAgency agency, List<PncpCity> cities, boolean hasUnits) {

    public static LocatedAgency withoutUnits(PncpAgency agency) {
        return new LocatedAgency(agency, List.of(), false);
    }

    public static LocatedAgency withUnknownUnits(PncpAgency agency) {
        return new LocatedAgency(agency, List.of(), true);
    }

    public boolean isIn(String state) {
        return cities.stream().anyMatch(city -> city.isIn(state));
    }

    public boolean mayBeIn(String state) {
        return cities.isEmpty() || isIn(state);
    }

    public LocatedAgency onlyIn(String state) {
        List<PncpCity> citiesOfState = cities.stream()
                .filter(city -> city.isIn(state))
                .toList();

        return new LocatedAgency(agency, citiesOfState, hasUnits);
    }

}
