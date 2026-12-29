package com.chatbot.licitai.domains.uploadedfile.dtos;

import com.chatbot.licitai.domains.bidding.dtos.BiddingResponse;
import com.chatbot.licitai.domains.uploadedfile.UploadedFileType;

import java.util.List;
import java.util.UUID;

public record UploadedFileResponse(

        UUID id,
        String name,
        int pageCount,
        List<Integer> emptyPages,
        UploadedFileType type,
        BiddingResponse bidding

) {
}
