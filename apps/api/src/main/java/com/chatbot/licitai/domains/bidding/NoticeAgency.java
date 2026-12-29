package com.chatbot.licitai.domains.bidding;

import java.util.List;

public record NoticeAgency(List<String> levels, String city, String state, String uasg) {

    private static final int MAX_CITY_LENGTH = 100;

    public NoticeAgency {
        levels = levels.isEmpty() ? null : List.copyOf(levels);
        city = city == null || city.isBlank() || city.length() > MAX_CITY_LENGTH ? null : city.strip();
        state = state != null && state.matches("[A-Z]{2}") ? state : null;
    }

}
