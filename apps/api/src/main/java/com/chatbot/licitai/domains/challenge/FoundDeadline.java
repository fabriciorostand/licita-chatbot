package com.chatbot.licitai.domains.challenge;

import com.chatbot.licitai.domains.uploadedfile.chunk.PageReference;

public record FoundDeadline(Integer businessDays, String channel, PageReference reference) {

    public static FoundDeadline none() {
        return new FoundDeadline(null, "", null);
    }

    public boolean wasFound() {
        return businessDays != null && reference != null;
    }

    public boolean hasChannel() {
        return channel != null && !channel.isBlank();
    }

}
