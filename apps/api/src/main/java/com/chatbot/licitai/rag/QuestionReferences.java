package com.chatbot.licitai.rag;

import java.util.List;

public record QuestionReferences(

        List<LegalCitation> citations,
        List<String> documentNames

) {
}
