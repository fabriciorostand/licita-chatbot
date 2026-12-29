package com.chatbot.licitai.domains.guard;

import com.chatbot.licitai.domains.uploadedfile.chunk.PageSplitter;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class CostSheetGuard {

    private static final int PASSAGE_LENGTH = 1000;

    private final InputGuard inputGuard;
    private final PageSplitter pageSplitter;

    public boolean blocks(String text) {
        return pageSplitter.split(text, PASSAGE_LENGTH)
                .stream()
                .anyMatch(inputGuard::blocksInCostSheet);
    }

}
