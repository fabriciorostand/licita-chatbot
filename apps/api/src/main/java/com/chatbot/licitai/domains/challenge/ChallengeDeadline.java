package com.chatbot.licitai.domains.challenge;

import com.chatbot.licitai.domains.uploadedfile.chunk.PageReference;

import java.time.LocalDate;

public record ChallengeDeadline(LocalDate limit, PageReference reference, String notice) {
}
