package com.chatbot.licitai.domains.compliance;

import java.time.LocalDate;

public record ReferenceDate(LocalDate date, String note, boolean tightForRenewal) {
}
