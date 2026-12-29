package com.chatbot.licitai.domains.assistant;

import com.chatbot.licitai.domains.chat.ChatRequestContext;
import org.springframework.ai.chat.client.ChatClientRequest;
import org.springframework.ai.chat.client.ChatClientResponse;
import org.springframework.ai.chat.client.advisor.ToolCallingAdvisor;
import org.springframework.ai.chat.client.advisor.api.StreamAdvisorChain;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.ToolResponseMessage;
import org.springframework.ai.chat.messages.ToolResponseMessage.ToolResponse;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.model.tool.ToolCallingChatOptions;
import org.springframework.ai.model.tool.ToolCallingManager;
import org.springframework.ai.model.tool.ToolExecutionResult;
import org.springframework.ai.util.json.JsonParser;

import java.util.List;
import java.util.stream.Stream;

public class ToolRoundsAdvisor extends ToolCallingAdvisor {

    private static final String PROGRESS = "Analisando informações encontradas";

    private final int maxRounds;
    private final String lastRoundMessage;
    private final String refusedCallMessage;

    public ToolRoundsAdvisor(ToolCallingManager toolCallingManager, int maxRounds, String lastRoundMessage, String refusedCallMessage) {
        super(toolCallingManager, DEFAULT_TOOL_EXECUTION_ELIGIBILITY_CHECKER, DEFAULT_ORDER, true);
        this.maxRounds = maxRounds;
        this.lastRoundMessage = lastRoundMessage;
        this.refusedCallMessage = JsonParser.toJson(refusedCallMessage);
    }

    @Override
    protected ChatClientRequest doBeforeStream(ChatClientRequest request, StreamAdvisorChain chain) {
        if (roundsIn(request.prompt()) < maxRounds) {
            return request;
        }

        return request.mutate()
                .prompt(withoutTools(request.prompt()))
                .build();
    }

    @Override
    protected List<Message> doGetNextInstructionsForToolCallStream(ChatClientRequest request, ChatClientResponse response,
                                                                   ToolExecutionResult result) {
        chatRequestOf(request.prompt()).showProgress(PROGRESS);

        return super.doGetNextInstructionsForToolCallStream(request, response, result)
                .stream()
                .map(this::explainRefusedCalls)
                .toList();
    }

    private ChatRequestContext chatRequestOf(Prompt prompt) {
        ToolCallingChatOptions options = (ToolCallingChatOptions) prompt.getOptions();

        return ChatRequestContext.of(new ToolContext(options.getToolContext()));
    }

    private Message explainRefusedCalls(Message message) {
        if (!(message instanceof ToolResponseMessage toolMessage)) {
            return message;
        }

        List<ToolResponse> responses = toolMessage.getResponses()
                .stream()
                .map(response -> wasExecuted(response) ? response : new ToolResponse(response.id(), response.name(), refusedCallMessage))
                .toList();

        return ToolResponseMessage.builder()
                .responses(responses)
                .metadata(toolMessage.getMetadata())
                .build();
    }

    private boolean wasExecuted(ToolResponse response) {
        return response.responseData().startsWith("\"");
    }

    private long roundsIn(Prompt prompt) {
        return prompt.getInstructions()
                .stream()
                .filter(ToolResponseMessage.class::isInstance)
                .count();
    }

    private Prompt withoutTools(Prompt prompt) {
        ToolCallingChatOptions options = ((ToolCallingChatOptions) prompt.getOptions())
                .mutate()
                .toolCallbacks(List.of())
                .build();
        List<Message> messages = Stream.concat(prompt.getInstructions().stream(), Stream.of(new UserMessage(lastRoundMessage)))
                .toList();

        return new Prompt(messages, options);
    }

}
