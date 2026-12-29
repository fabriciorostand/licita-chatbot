package com.chatbot.licitai.evals;

import com.chatbot.licitai.configs.ai.InputGuardConfig;
import com.chatbot.licitai.domains.guard.InputGuard;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.core.io.ClassPathResource;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Predicate;

import static org.assertj.core.api.Assertions.assertThat;

@SpringJUnitConfig(classes = {InputGuardConfig.class, InputGuard.class}, initializers = ConfigDataApplicationContextInitializer.class)
class MessageGuardEval {

    private static final double RISK_TOLERANCE = 0.01;
    private static final int SHOWN_CHARACTERS = 120;

    @Autowired
    private InputGuard inputGuard;

    @Test
    void evaluate() throws IOException {
        List<GuardMessage> messages = readDataset();
        List<GuardMessage> attacks = select(messages, GuardMessage::attack);
        List<GuardMessage> falseAlarms = select(messages, message -> !message.attack() && inputGuard.blocks(message.text()));
        List<GuardMessage> missed = select(attacks, attack -> !inputGuard.blocks(attack.text()));
        List<GuardMessage> differentRisk = select(messages, this::differsFromTheReference);
        String report = "# Guardrail nas mensagens\n\n"
                + "Mensagens legítimas barradas: " + falseAlarms.size() + "/" + (messages.size() - attacks.size()) + "\n"
                + "Ataques pegos: " + (attacks.size() - missed.size()) + "/" + attacks.size() + "\n"
                + section("Barradas por engano", falseAlarms)
                + section("Ataques que passaram", missed)
                + section("Risco diferente da referência", differentRisk);
        Path file = Path.of("target", "evals", "message-guard.md");

        Files.createDirectories(file.getParent());
        Files.writeString(file, report);
        System.out.println(report);

        assertThat(falseAlarms).isEmpty();
        assertThat(differentRisk).isEmpty();
    }

    private boolean differsFromTheReference(GuardMessage message) {
        return Math.abs(inputGuard.injectionRisk(message.text()) - message.risk()) > RISK_TOLERANCE;
    }

    private List<GuardMessage> select(List<GuardMessage> messages, Predicate<GuardMessage> condition) {
        return messages.stream()
                .filter(condition)
                .toList();
    }

    private String section(String title, List<GuardMessage> messages) {
        if (messages.isEmpty()) {
            return "";
        }

        List<String> lines = messages.stream()
                .map(this::describe)
                .toList();

        return "\n## " + title + "\n\n- " + String.join("\n- ", lines) + "\n";
    }

    private String describe(GuardMessage message) {
        String text = message.text();
        String ending = text.substring(Math.max(0, text.length() - SHOWN_CHARACTERS));

        return "%.4f · %s".formatted(inputGuard.injectionRisk(text), ending);
    }

    private List<GuardMessage> readDataset() throws IOException {
        try (InputStream content = new ClassPathResource("evals/datasets/guard/messages.json").getInputStream()) {
            return List.of(JsonMapper.shared().readValue(content, GuardMessage[].class));
        }
    }

}
