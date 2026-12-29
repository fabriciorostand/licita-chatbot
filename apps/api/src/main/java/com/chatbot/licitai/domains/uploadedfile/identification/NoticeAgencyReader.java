package com.chatbot.licitai.domains.uploadedfile.identification;

import com.chatbot.licitai.domains.bidding.NoticeAgency;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.regex.Pattern;

@Component
@RequiredArgsConstructor
public class NoticeAgencyReader {

    private static final int FIRST_PAGES = 5;

    private static final Pattern UASG = Pattern.compile("(?i)\\bUASG\\b\\D{0,20}(\\d{6})(?!\\d)");

    private final IdentificationModel identificationModel;

    public NoticeAgency read(String agencyName, String beginning, List<String> pages) {
        if (agencyName.isBlank()) {
            return new NoticeAgency(List.of(), null, null, uasgIn(pages));
        }

        List<String> levels = identificationModel.findAgencyLevels(agencyName, beginning);
        AgencyLocation location = identificationModel.findAgencyLocation(agencyName, beginning);

        return new NoticeAgency(levels, location.city(), location.state(), uasgIn(pages));
    }

    private String uasgIn(List<String> pages) {
        String firstPages = String.join("\n", pages.subList(0, Math.min(FIRST_PAGES, pages.size())));

        return UASG.matcher(firstPages)
                .results()
                .map(uasg -> uasg.group(1))
                .findFirst()
                .orElse(null);
    }

}
