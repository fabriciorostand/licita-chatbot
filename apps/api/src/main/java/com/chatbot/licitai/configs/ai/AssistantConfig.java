package com.chatbot.licitai.configs.ai;

import com.chatbot.licitai.configs.ai.model.LlmCallClients;
import com.chatbot.licitai.configs.langfuse.LlmCall;
import com.chatbot.licitai.domains.assistant.ToolRoundsAdvisor;
import com.chatbot.licitai.domains.assistant.tools.AssistantTool;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.MessageChatMemoryAdvisor;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.prompt.PromptTemplate;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.Resource;

import java.util.List;

@Configuration
@EnableConfigurationProperties(AssistantProperties.class)
public class AssistantConfig {

    @Value("classpath:ai/prompts/assistant/assistant-system.st")
    private Resource systemPrompt;

    @Value("classpath:ai/prompts/shared/refusal.st")
    private Resource refusalPrompt;

    @Value("classpath:ai/prompts/shared/reading-material.st")
    private Resource readingMaterialPrompt;

    @Value("classpath:ai/prompts/assistant/last-tool-round.st")
    private Resource lastToolRoundPrompt;

    @Value("classpath:ai/prompts/assistant/refused-tool-call.st")
    private Resource refusedToolCallPrompt;

    @Value("classpath:ai/prompts/assistant/file-message.st")
    private Resource fileMessagePrompt;

    @Value("classpath:ai/prompts/messages/missing-notice.st")
    private Resource missingNoticePrompt;

    @Bean
    public ToolRoundsAdvisor toolRoundsAdvisor(ToolCallingManager toolCallingManager, AssistantProperties properties) {
        String lastRoundMessage = new PromptTemplate(lastToolRoundPrompt).render();
        String refusedCallMessage = new PromptTemplate(refusedToolCallPrompt).render();

        return new ToolRoundsAdvisor(toolCallingManager, properties.maxToolRounds(), lastRoundMessage, refusedCallMessage);
    }

    @Bean
    public ChatClient assistantChatClient(LlmCallClients llmCallClients,
                                          ChatMemory chatMemory,
                                          ToolRoundsAdvisor toolRoundsAdvisor,
                                          List<AssistantTool> tools) {
        String refusal = new PromptTemplate(refusalPrompt).render();
        String readingMaterial = new PromptTemplate(readingMaterialPrompt).render();

        return llmCallClients.builderFor(LlmCall.CONDUCT_CHAT)
                .defaultSystem(system -> system
                        .text(systemPrompt)
                        .param("refusal", refusal)
                        .param("readingMaterial", readingMaterial))
                .defaultTools(tools.toArray())
                .defaultAdvisors(advisors -> advisors
                        .advisors(
                                MessageChatMemoryAdvisor.builder(chatMemory).build(),
                                toolRoundsAdvisor
                        ))
                .build();
    }

    @Bean
    public PromptTemplate fileMessageTemplate() {
        return new PromptTemplate(fileMessagePrompt);
    }

    @Bean
    public PromptTemplate missingNoticeTemplate() {
        return new PromptTemplate(missingNoticePrompt);
    }

}
