package com.chatbot.licitai.domains.biddingresult.pncp;

import java.util.List;

public record FoundPurchases(List<PncpPurchase> matching, List<PncpPurchase> similar, List<PncpPurchase> others) {

    public static FoundPurchases matching(List<PncpPurchase> purchases) {
        return new FoundPurchases(purchases, List.of(), List.of());
    }

    public static FoundPurchases similar(List<PncpPurchase> purchases) {
        return new FoundPurchases(List.of(), purchases, List.of());
    }

    public static FoundPurchases others(List<PncpPurchase> purchases) {
        return new FoundPurchases(List.of(), List.of(), purchases);
    }

    public boolean isEmpty() {
        return matching.isEmpty() && similar.isEmpty() && others.isEmpty();
    }

}
