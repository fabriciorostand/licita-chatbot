package com.chatbot.licitai.domains.biddingresult.pncp;

import java.util.List;

public record FoundAgencies(List<LocatedAgency> sameName, List<LocatedAgency> similarName, boolean hasMore) {

    public boolean isEmpty() {
        return sameName.isEmpty() && similarName.isEmpty();
    }

}
