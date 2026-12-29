package com.chatbot.licitai.configs.ai.model;

import okhttp3.Interceptor;
import okhttp3.MediaType;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.ResponseBody;
import okio.Buffer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;

import java.io.IOException;

public class OpenRouterReasoningInterceptor implements Interceptor {

    private static final String REASONING = "reasoning_details";
    private static final String TOOL_CALLS = "tool_calls";
    private static final MediaType JSON = MediaType.get("application/json");

    private final JsonMapper jsonMapper = JsonMapper.builder().build();

    @Override
    public Response intercept(Chain chain) throws IOException {
        Response response = chain.proceed(withReasoningInMessages(chain.request()));

        return isCompletion(response) ? withReasoningInToolCalls(response) : response;
    }

    private Request withReasoningInMessages(Request request) throws IOException {
        Buffer body = new Buffer();
        request.body().writeTo(body);
        JsonNode prompt = jsonMapper.readTree(body.readUtf8());
        prompt.path("messages").forEach(this::moveReasoningToMessage);

        return request.newBuilder()
                .method(request.method(), RequestBody.create(jsonMapper.writeValueAsString(prompt), JSON))
                .build();
    }

    private Response withReasoningInToolCalls(Response response) throws IOException {
        JsonNode completion = jsonMapper.readTree(response.body().string());
        completion.path("choices").forEach(choice -> copyReasoningToToolCall(choice.path("message")));

        return response.newBuilder()
                .body(ResponseBody.create(jsonMapper.writeValueAsString(completion), JSON))
                .build();
    }

    private void moveReasoningToMessage(JsonNode message) {
        JsonNode toolCall = message.path(TOOL_CALLS).path(0);

        if (toolCall.has(REASONING)) {
            ((ObjectNode) message).set(REASONING, ((ObjectNode) toolCall).remove(REASONING));
        }
    }

    private void copyReasoningToToolCall(JsonNode message) {
        JsonNode toolCall = message.path(TOOL_CALLS).path(0);

        if (toolCall.isObject() && message.path(REASONING).isArray()) {
            ((ObjectNode) toolCall).set(REASONING, message.get(REASONING));
        }
    }

    private boolean isCompletion(Response response) {
        MediaType contentType = response.body().contentType();

        return response.isSuccessful() && contentType != null && contentType.subtype().equals(JSON.subtype());
    }

}
