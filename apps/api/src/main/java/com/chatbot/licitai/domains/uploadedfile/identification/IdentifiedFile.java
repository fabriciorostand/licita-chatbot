package com.chatbot.licitai.domains.uploadedfile.identification;

import com.chatbot.licitai.domains.bidding.BiddingDetails;
import com.chatbot.licitai.domains.uploadedfile.UploadedFileType;

public record IdentifiedFile(

        UploadedFileType type,
        Integer termsStartPage,
        BiddingDetails bidding

) {
}
