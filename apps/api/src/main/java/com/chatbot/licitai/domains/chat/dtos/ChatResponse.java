package com.chatbot.licitai.domains.chat.dtos;

import java.time.Instant;
import java.util.UUID;

public record ChatResponse(

        UUID chatId,
        String title,
        Instant createdAt

) {
}
