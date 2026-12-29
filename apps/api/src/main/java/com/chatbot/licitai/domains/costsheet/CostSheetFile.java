package com.chatbot.licitai.domains.costsheet;

import com.chatbot.licitai.domains.bidding.BiddingDetails;
import org.springframework.util.StringUtils;

import java.util.stream.Collectors;
import java.util.stream.Stream;

public record CostSheetFile(BiddingDetails bidding, CostSheetEntity costSheet) {

    public String text() {
        return Stream.of(biddingTexts(), assumptions(), costNames())
                .flatMap(texts -> texts)
                .filter(StringUtils::hasText)
                .collect(Collectors.joining("\n"));
    }

    private Stream<String> biddingTexts() {
        return Stream.of(bidding.agencyName(), bidding.modality(), bidding.number(), bidding.processNumber(), bidding.object());
    }

    private Stream<String> assumptions() {
        return Stream.of(costSheet.getCollectiveAgreement(), costSheet.getTaxRegime());
    }

    private Stream<String> costNames() {
        return Stream.of(
                costSheet.getRoles().stream().map(CostSheetRole::name),
                costSheet.getItems().stream().map(CostSheetItem::description),
                costSheet.getTaxes().stream().map(CostSheetTax::name)
        ).flatMap(names -> names);
    }

}
