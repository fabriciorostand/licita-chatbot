package com.chatbot.licitai.configs.ai;

import com.chatbot.licitai.configs.ai.model.LlmCallClients;
import com.chatbot.licitai.configs.langfuse.LlmCall;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.prompt.PromptTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.Resource;

import java.util.function.Consumer;

@Configuration
public class ReadingConfig {

    @Value("classpath:ai/prompts/analysis/requirements-reading.st")
    private Resource requirementsPrompt;

    @Value("classpath:ai/prompts/analysis/clauses-reading.st")
    private Resource clausesPrompt;

    @Value("classpath:ai/prompts/analysis/clauses-evaluation.st")
    private Resource evaluationPrompt;

    @Value("classpath:ai/prompts/analysis/inconsistencies-reading.st")
    private Resource inconsistenciesPrompt;

    @Value("classpath:ai/prompts/shared/reading-material.st")
    private Resource readingMaterialPrompt;

    @Bean
    public ChatClient requirementsReadingChatClient(LlmCallClients llmCallClients) {
        return llmCallClients.builderFor(LlmCall.READ_WHOLE_FILE)
                .defaultSystem(readingWith(requirementsPrompt))
                .build();
    }

    @Bean
    public ChatClient clausesReadingChatClient(LlmCallClients llmCallClients) {
        return llmCallClients.builderFor(LlmCall.READ_CLAUSES)
                .defaultSystem(readingWith(clausesPrompt))
                .build();
    }

    @Bean
    public ChatClient clausesEvaluationChatClient(LlmCallClients llmCallClients) {
        return llmCallClients.builderFor(LlmCall.EVALUATE_CLAUSES)
                .defaultSystem(evaluationPrompt)
                .build();
    }

    @Bean
    public ChatClient inconsistenciesReadingChatClient(LlmCallClients llmCallClients) {
        return llmCallClients.builderFor(LlmCall.READ_INCONSISTENCIES)
                .defaultSystem(readingWith(inconsistenciesPrompt))
                .build();
    }

    private Consumer<ChatClient.PromptSystemSpec> readingWith(Resource prompt) {
        String readingMaterial = new PromptTemplate(readingMaterialPrompt).render();

        return system -> system
                .text(prompt)
                .param("readingMaterial", readingMaterial);
    }

}
