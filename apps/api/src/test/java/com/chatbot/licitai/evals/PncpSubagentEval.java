package com.chatbot.licitai.evals;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.chatbot.licitai.configs.ai.PncpSubagentConfig;
import com.chatbot.licitai.configs.ai.model.ChatModels;
import com.chatbot.licitai.configs.ai.model.LlmCallClients;
import com.chatbot.licitai.configs.ai.model.LlmCallProperties;
import com.chatbot.licitai.configs.ai.model.ProviderPropertiesConfig;
import com.chatbot.licitai.domains.biddingresult.BiddingOutcome;
import com.chatbot.licitai.domains.biddingresult.BiddingOutcomeDescription;
import com.chatbot.licitai.domains.biddingresult.BiddingResultService;
import com.chatbot.licitai.domains.biddingresult.OutcomeStatus;
import com.chatbot.licitai.domains.biddingresult.pncp.PncpAgencyFinder;
import com.chatbot.licitai.domains.biddingresult.pncp.PncpPublisherSearch;
import com.chatbot.licitai.domains.biddingresult.pncp.PncpPurchaseMatcher;
import com.chatbot.licitai.domains.biddingresult.pncp.PncpPurchaseSearch;
import com.chatbot.licitai.domains.biddingresult.subagent.PncpSubagent;
import com.chatbot.licitai.domains.biddingresult.subagent.PncpSubagentDescription;
import com.chatbot.licitai.domains.biddingresult.subagent.PncpSubagentTools;
import com.chatbot.licitai.domains.chat.ChatRequestContext;
import com.chatbot.licitai.evals.PncpSearchCase.Turn;
import com.chatbot.licitai.evals.PncpSearchCase.Verdict;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.memory.MessageWindowChatMemory;
import org.springframework.ai.model.ollama.autoconfigure.OllamaApiAutoConfiguration;
import org.springframework.ai.model.ollama.autoconfigure.OllamaEmbeddingAutoConfiguration;
import org.springframework.ai.model.tool.autoconfigure.ToolCallingAutoConfiguration;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.micrometer.observation.autoconfigure.ObservationAutoConfiguration;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.ClassPathResource;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockingDetails;
import static org.mockito.Mockito.when;

class PncpSubagentEval {

    private static final long SECONDS_BETWEEN_REQUESTS = 15;
    private static final long MINUTES_PER_REQUEST = 2;
    private static final JsonMapper JSON = new JsonMapper();

    @Test
    void evaluate() throws IOException {
        EvalMatrix matrix = read(System.getProperty("eval.matrix", "evals/smoke.json"), new TypeReference<>() {});
        List<PncpSearchCase> cases = read("evals/datasets/bidding/pncp-searches.json", new TypeReference<>() {});

        for (EvalConfig config : matrix.configs()) {
            runConfig(config, cases);
        }
    }

    private void runConfig(EvalConfig config, List<PncpSearchCase> cases) throws IOException {
        String model = config.calls()
                .getOrDefault("consult-pncp", new CallChoice(config.provider(), config.model()))
                .model();

        try (ConfigurableApplicationContext context = start(config)) {
            ListAppender<ILoggingEvent> failures = failuresOfTheSubagent();
            RecordedPncpApi pncpApi = context.getBean(RecordedPncpApi.class);
            Set<String> notRecorded = new TreeSet<>();
            List<Verdict> verdicts = new ArrayList<>();
            StringBuilder answers = new StringBuilder();

            for (PncpSearchCase searchCase : cases) {
                Verdict verdict = verdictOf(context, searchCase, answers);
                Set<String> missing = pncpApi.takeNotRecorded();
                notRecorded.addAll(missing);
                verdicts.add(missing.isEmpty() ? verdict : Verdict.NOT_RECORDED);
                save(model, "# Conversas com o subagente do PNCP · " + model + "\n\n"
                        + summaryOf(verdicts)
                        + section("Consultas ao PNCP sem gravação", List.copyOf(notRecorded))
                        + section("Respostas vazias e falhas do modelo", failures.list.stream().map(this::describe).toList())
                        + answers);

                if (hasFailed(failures)) {
                    break;
                }
            }

            assertThat(hasFailed(failures)).as("O serviço do modelo falhou, e a rodada parou no meio").isFalse();
        }
    }

    private Verdict verdictOf(ConfigurableApplicationContext context, PncpSearchCase searchCase, StringBuilder answers) {
        BiddingResultService biddingResultService = context.getBean(BiddingResultService.class);
        List<Verdict> verdicts = new ArrayList<>();
        ChatRequestContext chatRequest = new ChatRequestContext(searchCase.id());
        chatRequest.setChatId(UUID.randomUUID());

        for (Turn turn : searchCase.turns()) {
            waitForTheQuota();
            clearInvocations(biddingResultService);
            String answer = consult(context.getBean(PncpSubagent.class), chatRequest, turn);
            List<String> delivered = mockingDetails(biddingResultService)
                    .getInvocations()
                    .stream()
                    .map(call -> call.<String>getArgument(0))
                    .toList();
            Verdict verdict = turn.verdictOf(answer, delivered);
            verdicts.add(verdict);
            answers.append("\n## ").append(searchCase.id()).append(" · ").append(verdict.label())
                    .append("\n\n> ").append(turn.request())
                    .append("\n\n").append(answer).append("\n");
        }

        return Collections.max(verdicts);
    }

    private String consult(PncpSubagent subagent, ChatRequestContext chatRequest, Turn turn) {
        return CompletableFuture.supplyAsync(() -> subagent.consult(chatRequest, turn.request()))
                .completeOnTimeout(Turn.TIMED_OUT, MINUTES_PER_REQUEST, TimeUnit.MINUTES)
                .join();
    }

    private void waitForTheQuota() {
        try {
            TimeUnit.SECONDS.sleep(Long.getLong("eval.pause", SECONDS_BETWEEN_REQUESTS));
        } catch (InterruptedException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private ListAppender<ILoggingEvent> failuresOfTheSubagent() {
        ListAppender<ILoggingEvent> failures = new ListAppender<>();
        failures.start();
        ((Logger) LoggerFactory.getLogger(PncpSubagent.class)).addAppender(failures);

        return failures;
    }

    private boolean hasFailed(ListAppender<ILoggingEvent> failures) {
        return failures.list.stream()
                .anyMatch(failure -> failure.getThrowableProxy() != null);
    }

    private void save(String model, String report) throws IOException {
        Path file = Path.of("target", "evals", "pncp-searches-" + model.replaceAll("[^A-Za-z0-9.]+", "-") + ".md");

        Files.createDirectories(file.getParent());
        Files.writeString(file, report);
    }

    private String summaryOf(List<Verdict> verdicts) {
        return Arrays.stream(Verdict.values())
                .map(verdict -> "- " + verdict.label() + ": " + Collections.frequency(verdicts, verdict) + "/" + verdicts.size())
                .collect(Collectors.joining("\n", "", "\n"));
    }

    private String describe(ILoggingEvent failure) {
        if (failure.getThrowableProxy() == null) {
            return failure.getFormattedMessage();
        }

        return failure.getFormattedMessage() + ": " + failure.getThrowableProxy().getMessage();
    }

    private String section(String title, List<String> lines) {
        if (lines.isEmpty()) {
            return "";
        }

        return "\n## " + title + "\n\n- " + String.join("\n- ", lines) + "\n";
    }

    private ConfigurableApplicationContext start(EvalConfig config) {
        return new SpringApplicationBuilder(Subagent.class)
                .web(WebApplicationType.NONE)
                .profiles("eval")
                .run(config.arguments().toArray(String[]::new));
    }

    private static <T> T read(String path, TypeReference<T> type) throws IOException {
        try (InputStream content = new ClassPathResource(path).getInputStream()) {
            return JSON.readValue(content, type);
        }
    }

    @ImportAutoConfiguration({
            ObservationAutoConfiguration.class,
            OllamaApiAutoConfiguration.class,
            OllamaEmbeddingAutoConfiguration.class,
            ToolCallingAutoConfiguration.class
    })
    @EnableConfigurationProperties(LlmCallProperties.class)
    @Import({
            ProviderPropertiesConfig.class,
            ChatModels.class,
            LlmCallClients.class,
            PncpSubagentConfig.class,
            PncpSubagent.class,
            PncpSubagentTools.class,
            PncpSubagentDescription.class,
            BiddingOutcomeDescription.class,
            PncpAgencyFinder.class,
            PncpPurchaseSearch.class,
            PncpPurchaseMatcher.class
    })
    static class Subagent {

        @Bean
        RecordedPncpApi pncpApi() throws IOException {
            return new RecordedPncpApi(read("evals/files/pncp-2026.json", new TypeReference<>() {}));
        }

        @Bean
        PncpPublisherSearch pncpPublisherSearch() {
            return mock(PncpPublisherSearch.class);
        }

        @Bean
        BiddingResultService biddingResultService(RecordedPncpApi pncpApi) {
            BiddingResultService biddingResultService = mock(BiddingResultService.class);
            when(biddingResultService.outcomeOf(anyString())).thenAnswer(call -> pncpApi.purchaseNumbered(call.getArgument(0))
                    .map(purchase -> BiddingOutcome.withoutWinner(List.of(purchase)))
                    .orElse(BiddingOutcome.without(OutcomeStatus.NOT_FOUND)));

            return biddingResultService;
        }

        @Bean
        ChatMemory chatMemory() {
            return MessageWindowChatMemory.builder().build();
        }

        @Bean
        Clock clock() {
            return Clock.fixed(Instant.parse("2026-12-28T15:00:00Z"), ZoneId.of("America/Sao_Paulo"));
        }

    }

}
