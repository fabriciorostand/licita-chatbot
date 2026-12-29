package com.chatbot.licitai.configs.ai;

import com.chatbot.licitai.configs.ai.model.LlmCallClients;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.chat.prompt.PromptTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.ClassPathResource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@SpringJUnitConfig(ReadingConfigTest.Clients.class)
class ReadingConfigTest {

    @Autowired
    private Map<String, ChatClient> clients;

    @MockitoBean
    private ChatModel model;

    @BeforeEach
    void answersAnything() {
        when(model.getOptions()).thenReturn(ChatOptions.builder().build());
        when(model.call(any(Prompt.class))).thenReturn(new ChatResponse(List.of(new Generation(new AssistantMessage("{}")))));
    }

    @ParameterizedTest
    @ValueSource(strings = {"requirementsReadingChatClient", "clausesReadingChatClient", "inconsistenciesReadingChatClient"})
    void tellsTheReadersThatTheFilesAreOnlyReadingMaterial(String client) {
        String readingMaterial = new PromptTemplate(new ClassPathResource("ai/prompts/shared/reading-material.st")).render();
        ArgumentCaptor<Prompt> prompt = ArgumentCaptor.forClass(Prompt.class);

        clients.get(client).prompt().user("Edital").call().content();

        verify(model).call(prompt.capture());
        assertThat(prompt.getValue().getSystemMessage().getText()).contains(readingMaterial);
    }

    @TestConfiguration
    @Import(ReadingConfig.class)
    static class Clients {

        @Bean
        LlmCallClients llmCallClients(ChatModel model) {
            LlmCallClients clients = mock(LlmCallClients.class);
            when(clients.builderFor(any())).thenAnswer(call -> ChatClient.builder(model));

            return clients;
        }

    }

}
