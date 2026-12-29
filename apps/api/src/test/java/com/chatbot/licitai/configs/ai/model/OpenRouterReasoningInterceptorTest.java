package com.chatbot.licitai.configs.ai.model;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.context.ConfigurableApplicationContext;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class OpenRouterReasoningInterceptorTest {

    private static final String REASONING = """
            [{"type": "reasoning.encrypted", "data": "c2lnbmF0dXJl+/==", "id": "call_1", "format": "google-gemini-v1", "index": 0}]""";
    private static final String TOOL_CALLS = """
            [{"id": "call_1", "type": "function", "function": {"name": "today", "arguments": "{}"}},
            {"id": "call_2", "type": "function", "function": {"name": "today", "arguments": "{}"}}]""";
    private static final String ANSWER = """
            {"role": "assistant", "content": "Hoje é segunda."}""";

    private final JsonMapper jsonMapper = JsonMapper.builder().build();
    private final List<JsonNode> requests = new ArrayList<>();
    private final Deque<String> answers = new ArrayDeque<>();
    private HttpServer server;

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        server.createContext("/", exchange -> {
            JsonNode request = jsonMapper.readTree(exchange.getRequestBody().readAllBytes());
            requests.add(request);
            byte[] body = answers.remove().getBytes(StandardCharsets.UTF_8);
            boolean streamed = request.path("stream").asBoolean();
            exchange.getResponseHeaders().add("Content-Type", streamed ? "text/event-stream" : "application/json");
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    @Test
    void returnsTheReasoningOfTheMessageThatCalledTheTools() {
        answers.add(completion("""
                {"role": "assistant", "content": null, "tool_calls": %s, "reasoning_details": %s}""".formatted(TOOL_CALLS, REASONING)));
        answers.add(completion(ANSWER));

        assertThat(ask()).isEqualTo("Hoje é segunda.");

        JsonNode message = requests.get(1).path("messages").path(1);
        assertThat(message.path("reasoning_details")).isEqualTo(jsonMapper.readTree(REASONING));
        assertThat(message.path("tool_calls")).hasSize(2).noneMatch(toolCall -> toolCall.has("reasoning_details"));
    }

    @Test
    void addsNothingWhenTheModelSendsNoReasoning() {
        answers.add(completion("""
                {"role": "assistant", "content": null, "tool_calls": %s}""".formatted(TOOL_CALLS)));
        answers.add(completion(ANSWER));

        assertThat(ask()).isEqualTo("Hoje é segunda.");
        assertThat(requests.get(1).path("messages").path(1).has("reasoning_details")).isFalse();
    }

    @Test
    void keepsTheStreamedAnswer() {
        answers.add("""
                data: {"id": "1", "object": "chat.completion.chunk", "created": 1, "model": "m", "choices": [{"index": 0, "delta": {"role": "assistant", "content": "Oi"}, "finish_reason": "stop"}]}

                data: [DONE]

                """);

        try (ConfigurableApplicationContext context = startModels()) {
            assertThat(ChatClient.create(modelOf(context)).prompt("Oi").stream().content().collectList().block())
                    .containsExactly("Oi");
        }
    }

    private String ask() {
        try (ConfigurableApplicationContext context = startModels()) {
            return ChatClient.create(modelOf(context))
                    .prompt("Que dia é hoje?")
                    .tools(new Calendar())
                    .call()
                    .content();
        }
    }

    private ChatModel modelOf(ConfigurableApplicationContext context) {
        return context.getBean(ChatModels.class)
                .of(new LlmCallSettings(AiProvider.OPENROUTER, "google/gemini-3.5-flash-lite", null, null, null));
    }

    private ConfigurableApplicationContext startModels() {
        return ChatModelsTest.start("openrouter.base-url=http://localhost:" + server.getAddress().getPort());
    }

    private String completion(String message) {
        return """
                {"id": "1", "object": "chat.completion", "created": 1, "model": "m",
                "choices": [{"index": 0, "finish_reason": "stop", "message": %s}]}
                """.formatted(message);
    }

    static class Calendar {

        @Tool(description = "Diz o dia de hoje")
        String today() {
            return "segunda";
        }

    }

}
