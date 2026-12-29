package com.chatbot.licitai.configs.ai;

import com.chatbot.licitai.configs.ai.model.LlmCallClients;
import com.chatbot.licitai.configs.langfuse.LlmCall;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.Resource;

@Configuration
public class ComplianceConfig {

    @Value("classpath:ai/prompts/analysis/requirements-comparison.st")
    private Resource comparisonPrompt;

    @Bean
    public ChatClient requirementsComparisonChatClient(LlmCallClients llmCallClients) {
        return llmCallClients.builderFor(LlmCall.COMPARE_REQUIREMENTS)
                .defaultSystem(comparisonPrompt)
                .build();
    }

}
