package com.chatbot.licitai.configs.ai;

import com.chatbot.licitai.domains.assistant.tools.CompanyTool;
import com.chatbot.licitai.domains.assistant.tools.PncpTool;
import com.chatbot.licitai.domains.biddingresult.BiddingOutcomeDescription;
import com.chatbot.licitai.domains.biddingresult.BiddingResultService;
import com.chatbot.licitai.domains.biddingresult.subagent.PncpSubagent;
import com.chatbot.licitai.domains.chat.ChatRequestContext;
import com.chatbot.licitai.domains.company.CompanyProfileService;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.AssistantMessage.ToolCall;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.ai.model.tool.ToolExecutionResult;
import org.springframework.ai.model.tool.autoconfigure.ToolCallingAutoConfiguration;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

import java.util.List;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@SpringJUnitConfig(classes = ToolCallingAutoConfiguration.class, initializers = ConfigDataApplicationContextInitializer.class)
class ToolLimitsTest {

    private static final int BATCH = 200;
    private static final ToolCall PNCP_CALL = new ToolCall("1", "function", "searchPncp", "{\"request\": \"Pregão 5/2026\"}");
    private static final ToolCall COMPANY_CALL = new ToolCall("2", "function", "readCompanyProfile", "{\"subjects\": [\"FINANCES\"]}");

    private final PncpSubagent pncpSubagent = mock(PncpSubagent.class);
    private final CompanyProfileService companyProfileService = mock(CompanyProfileService.class);

    @Autowired
    private ToolCallingManager toolCallingManager;

    @Test
    void ignoresTheExcessOfPncpConsultations() {
        when(pncpSubagent.consult(any(), any())).thenReturn("Resultado");

        assertThat(callInBatch(PNCP_CALL)).hasSize(BATCH);
        verify(pncpSubagent, times(10)).consult(any(), any());
    }

    @Test
    void ignoresTheExcessOfConsultationsInTheSameAnswer() {
        when(pncpSubagent.consult(any(), any())).thenReturn("Resultado");
        when(companyProfileService.describe(any())).thenReturn("Perfil");

        assertThat(callInBatch(PNCP_CALL, COMPANY_CALL)).hasSize(BATCH);
        verify(pncpSubagent, times(10)).consult(any(), any());
        verify(companyProfileService, times(25)).describe(any());
    }

    private List<ToolResponseMessage.ToolResponse> callInBatch(ToolCall... tools) {
        PncpTool pncpTool = new PncpTool(mock(BiddingResultService.class), mock(BiddingOutcomeDescription.class), pncpSubagent);
        ToolCallingChatOptions options = ToolCallingChatOptions.builder()
                .toolCallbacks(ToolCallbacks.from(pncpTool, new CompanyTool(companyProfileService)))
                .toolContext(new ChatRequestContext("Pergunta").toToolContext())
                .build();
        List<ToolCall> calls = IntStream.range(0, BATCH)
                .mapToObj(number -> tools[number % tools.length])
                .toList();
        AssistantMessage message = AssistantMessage.builder()
                .content("")
                .toolCalls(calls)
                .build();
        ToolExecutionResult result = toolCallingManager.executeToolCalls(
                new Prompt(new UserMessage("Pergunta"), options), new ChatResponse(List.of(new Generation(message))));

        List<Message> history = result.conversationHistory();

        return ((ToolResponseMessage) history.get(history.size() - 1)).getResponses();
    }

}
