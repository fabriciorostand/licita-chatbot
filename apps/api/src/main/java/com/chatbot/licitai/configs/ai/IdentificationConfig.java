package com.chatbot.licitai.configs.ai;

import com.chatbot.licitai.configs.ai.model.LlmCallClients;
import com.chatbot.licitai.configs.langfuse.LlmCall;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.prompt.PromptTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.Resource;

@Configuration
public class IdentificationConfig {

    @Value("classpath:ai/prompts/identification/document-start.st")
    private Resource documentStartPrompt;

    @Value("classpath:ai/prompts/identification/bidding-details.st")
    private Resource biddingDetailsPrompt;

    @Value("classpath:ai/prompts/identification/agency-levels.st")
    private Resource agencyLevelsPrompt;

    @Value("classpath:ai/prompts/identification/agency-location.st")
    private Resource agencyLocationPrompt;

    @Value("classpath:ai/prompts/identification/registered-agency.st")
    private Resource registeredAgencyPrompt;

    @Value("classpath:ai/prompts/identification/estimated-value.st")
    private Resource estimatedValuePrompt;

    @Value("classpath:ai/prompts/identification/same-agency.st")
    private Resource sameAgencyPrompt;

    @Value("classpath:ai/prompts/identification/terms-notice.st")
    private Resource termsNoticePrompt;

    @Bean
    public ChatClient identificationChatClient(LlmCallClients llmCallClients) {
        return llmCallClients.builderFor(LlmCall.IDENTIFY_FILE)
                .build();
    }

    @Bean
    public PromptTemplate documentStartTemplate() {
        return new PromptTemplate(documentStartPrompt);
    }

    @Bean
    public PromptTemplate biddingDetailsTemplate() {
        return new PromptTemplate(biddingDetailsPrompt);
    }

    @Bean
    public PromptTemplate agencyLevelsTemplate() {
        return new PromptTemplate(agencyLevelsPrompt);
    }

    @Bean
    public PromptTemplate agencyLocationTemplate() {
        return new PromptTemplate(agencyLocationPrompt);
    }

    @Bean
    public PromptTemplate registeredAgencyTemplate() {
        return new PromptTemplate(registeredAgencyPrompt);
    }

    @Bean
    public PromptTemplate estimatedValueTemplate() {
        return new PromptTemplate(estimatedValuePrompt);
    }

    @Bean
    public PromptTemplate sameAgencyTemplate() {
        return new PromptTemplate(sameAgencyPrompt);
    }

    @Bean
    public PromptTemplate termsNoticeTemplate() {
        return new PromptTemplate(termsNoticePrompt);
    }

}
