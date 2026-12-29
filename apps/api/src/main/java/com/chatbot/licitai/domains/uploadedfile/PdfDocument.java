package com.chatbot.licitai.domains.uploadedfile;

import java.time.Instant;
import java.util.List;

public record PdfDocument(

        List<PdfPage> pages,
        Instant createdAt

) {
}
