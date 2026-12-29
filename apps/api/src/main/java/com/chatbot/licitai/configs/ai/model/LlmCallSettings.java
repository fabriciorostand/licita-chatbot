package com.chatbot.licitai.configs.ai.model;

public record LlmCallSettings(

        AiProvider provider,
        String model,
        Integer maxTokens,
        String reasoningEffort,
        Integer contextWindow

) {
}
