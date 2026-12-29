package com.chatbot.licitai.evals;

import com.chatbot.licitai.domains.bidding.NoticeAgency;
import com.chatbot.licitai.domains.biddingresult.pncp.PortalName;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

record NoticeAgencyCase(String file, List<String> levels, String city, String state, String uasg) {

    List<String> errorsIn(NoticeAgency agency) {
        List<String> readLevels = Optional.ofNullable(agency.levels())
                .orElse(List.of());
        List<String> errors = new ArrayList<>();

        levels.stream()
                .filter(level -> readLevels.stream().noneMatch(readLevel -> isOnly(level, readLevel)))
                .forEach(level -> errors.add("nível não lido: " + level));
        readLevels.stream()
                .filter(readLevel -> levels.stream().noneMatch(level -> isOnly(level, readLevel)))
                .forEach(readLevel -> errors.add("nível a mais: " + readLevel));

        if (agency.city() == null || !PortalName.of(agency.city()).equals(PortalName.of(city))) {
            errors.add("cidade: " + agency.city() + ", esperada " + city);
        }

        if (!state.equals(agency.state())) {
            errors.add("estado: " + agency.state() + ", esperado " + state);
        }

        if (!Objects.equals(uasg, agency.uasg())) {
            errors.add("UASG: " + agency.uasg() + ", esperada " + uasg);
        }

        return errors;
    }

    private boolean isOnly(String level, String readLevel) {
        List<String> mentioned = levels.stream()
                .filter(expected -> SavedRequirement.mentionsAny(readLevel, List.of(expected.split("\\|"))))
                .toList();

        return mentioned.equals(List.of(level));
    }

}
