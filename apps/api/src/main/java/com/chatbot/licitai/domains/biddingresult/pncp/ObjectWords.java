package com.chatbot.licitai.domains.biddingresult.pncp;

import java.util.Set;
import java.util.stream.Collectors;

public record ObjectWords(Set<String> roots) {

    private static final int SHORTEST_WORD = 3;
    private static final int ROOT_LENGTH = 6;

    public static ObjectWords of(String object) {
        Set<String> roots = PortalName.of(object).mainWords().stream()
                .filter(word -> word.length() >= SHORTEST_WORD)
                .map(word -> word.substring(0, Math.min(word.length(), ROOT_LENGTH)))
                .collect(Collectors.toSet());

        return new ObjectWords(roots);
    }

    public double shareIn(ObjectWords other) {
        long shared = roots.stream()
                .filter(other.roots::contains)
                .count();

        return (double) shared / Math.max(roots.size(), 1);
    }

}
