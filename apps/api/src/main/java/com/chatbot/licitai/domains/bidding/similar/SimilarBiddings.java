package com.chatbot.licitai.domains.bidding.similar;

import java.util.List;

public record SimilarBiddings(

        List<SimilarBidding> biddings

) {

    public SimilarBiddings {
        biddings = biddings == null ? List.of() : biddings;
    }

}
