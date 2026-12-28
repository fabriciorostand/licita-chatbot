package com.chatbot.licita.evals;

import com.chatbot.licita.configs.ai.IdentificationConfig;
import com.chatbot.licita.configs.ai.model.ChatModels;
import com.chatbot.licita.configs.ai.model.LlmCallClients;
import com.chatbot.licita.configs.ai.model.LlmCallProperties;
import com.chatbot.licita.configs.ai.model.ProviderPropertiesConfig;
import com.chatbot.licita.domains.uploadedfile.PdfReader;
import com.chatbot.licita.domains.uploadedfile.identification.FileIdentifier;
import com.chatbot.licita.domains.uploadedfile.identification.IdentificationModel;
import com.chatbot.licita.domains.uploadedfile.identification.NoticeAgencyReader;
import org.springframework.ai.model.ollama.autoconfigure.OllamaApiAutoConfiguration;
import org.springframework.ai.model.ollama.autoconfigure.OllamaEmbeddingAutoConfiguration;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.micrometer.observation.autoconfigure.ObservationAutoConfiguration;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Import;

final class IdentificationContext {

    private IdentificationContext() {
    }

    static ConfigurableApplicationContext start(EvalConfig config) {
        return new SpringApplicationBuilder(Components.class)
                .web(WebApplicationType.NONE)
                .profiles("eval")
                .run(config.arguments().toArray(String[]::new));
    }

    @ImportAutoConfiguration({
            ObservationAutoConfiguration.class,
            OllamaApiAutoConfiguration.class,
            OllamaEmbeddingAutoConfiguration.class
    })
    @EnableConfigurationProperties(LlmCallProperties.class)
    @Import({
            ProviderPropertiesConfig.class,
            ChatModels.class,
            LlmCallClients.class,
            IdentificationConfig.class,
            IdentificationModel.class,
            NoticeAgencyReader.class,
            FileIdentifier.class,
            PdfReader.class
    })
    static class Components {
    }

}
