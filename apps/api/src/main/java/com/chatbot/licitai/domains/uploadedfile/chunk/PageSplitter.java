package com.chatbot.licitai.domains.uploadedfile.chunk;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.MatchResult;
import java.util.regex.Pattern;

@Component
public class PageSplitter {

    private static final int MAX_CHARACTERS = 500;

    public List<String> split(String page) {
        return split(page, MAX_CHARACTERS);
    }

    public List<String> split(String page, int maxCharacters) {
        List<String> chunks = new ArrayList<>();
        StringBuilder chunk = new StringBuilder();

        for (String line : linesOf(page, maxCharacters)) {
            if (!chunk.isEmpty() && chunk.length() + line.length() >= maxCharacters) {
                chunks.add(chunk.toString());
                chunk.setLength(0);
            }

            chunk.append(chunk.isEmpty() ? "" : "\n").append(line);
        }

        if (!chunk.isEmpty()) {
            chunks.add(chunk.toString());
        }

        return chunks;
    }

    private List<String> linesOf(String page, int maxCharacters) {
        return Pattern.compile(".{1," + maxCharacters + "}")
                .matcher(page)
                .results()
                .map(MatchResult::group)
                .filter(line -> !line.isBlank())
                .toList();
    }

}
