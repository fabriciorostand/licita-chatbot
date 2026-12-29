package com.chatbot.licitai.evals;

import com.chatbot.licitai.domains.biddingresult.pncp.PncpAgency;
import com.chatbot.licitai.domains.biddingresult.pncp.PncpAgencyFinder;
import com.chatbot.licitai.domains.biddingresult.pncp.PncpCityAgencies;
import com.chatbot.licitai.domains.uploadedfile.identification.IdentificationModel;
import com.chatbot.licitai.evals.RegisteredAgencyDataset.RegisteredAgencyCase;
import com.chatbot.licitai.exceptions.FileIdentificationException;
import org.junit.jupiter.api.Test;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.io.ClassPathResource;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.when;

class RegisteredAgencyEval {

    private static final String STATE = "ES";

    private final JsonMapper jsonMapper = new JsonMapper();

    @Test
    void evaluate() throws IOException {
        EvalMatrix matrix = read(System.getProperty("eval.matrix", "evals/smoke.json"), new TypeReference<>() {});
        RegisteredAgencyDataset dataset = read("evals/datasets/bidding/registered-agencies.json", new TypeReference<>() {});

        for (EvalConfig config : matrix.configs()) {
            runConfig(config, dataset);
        }
    }

    private void runConfig(EvalConfig config, RegisteredAgencyDataset dataset) throws IOException {
        try (ConfigurableApplicationContext context = IdentificationContext.start(config)) {
            List<String> unanswered = new ArrayList<>();
            List<RegisteredAgencyCase> right = new ArrayList<>();
            List<String> notFound = new ArrayList<>();
            List<String> wrongAgencies = new ArrayList<>();
            PncpCityAgencies cityAgencies = new PncpCityAgencies(finderOf(dataset), modelOf(context, unanswered));

            for (RegisteredAgencyCase agencyCase : dataset.cases()) {
                List<String> chosen = cityAgencies.sameAs(List.of(agencyCase.agency()), agencyCase.city(), STATE)
                        .map(PncpAgency::name)
                        .toList();
                String line = agencyCase.agency() + " (" + agencyCase.city() + ")";

                if (agencyCase.isRight(chosen)) {
                    right.add(agencyCase);
                } else if (chosen.isEmpty()) {
                    notFound.add(line);
                } else {
                    wrongAgencies.add(line + ": " + String.join("; ", chosen));
                }
            }

            String report = "# Órgão do edital no cadastro do PNCP · " + config.name() + "\n\n"
                    + "Órgão está na lista: " + rate(right, dataset.cases(), true) + "\n"
                    + "Órgão não está na lista: " + rate(right, dataset.cases(), false) + "\n"
                    + section("Escolheu outro órgão", wrongAgencies)
                    + section("Não achou", notFound)
                    + section("Modelo sem resposta", unanswered);
            Path file = Path.of("target", "evals", "registered-agencies-" + config.fileName() + ".md");

            Files.createDirectories(file.getParent());
            Files.writeString(file, report);
            System.out.println(report);

            assertThat(unanswered).isEmpty();
        }
    }

    private PncpAgencyFinder finderOf(RegisteredAgencyDataset dataset) {
        PncpAgencyFinder finder = mock(PncpAgencyFinder.class);

        dataset.registeredNames()
                .forEach((city, names) -> when(finder.agenciesWith(city)).thenReturn(names.stream()
                        .map(name -> new PncpAgency(null, name))
                        .toList()));
        when(finder.publishersIn(any(), any())).thenAnswer(call -> call.getArgument(1));

        return finder;
    }

    private IdentificationModel modelOf(ConfigurableApplicationContext context, List<String> unanswered) {
        IdentificationModel model = spy(context.getBean(IdentificationModel.class));

        doAnswer(call -> {
            try {
                return call.callRealMethod();
            } catch (FileIdentificationException exception) {
                unanswered.add(call.getArgument(0));
                throw exception;
            }
        }).when(model).findRegisteredAgency(any(), any());

        return model;
    }

    private String rate(List<RegisteredAgencyCase> right, List<RegisteredAgencyCase> cases, boolean registered) {
        return count(right, registered) + "/" + count(cases, registered);
    }

    private long count(List<RegisteredAgencyCase> cases, boolean registered) {
        return cases.stream()
                .filter(agencyCase -> agencyCase.isRegistered() == registered)
                .count();
    }

    private String section(String title, List<String> lines) {
        if (lines.isEmpty()) {
            return "";
        }

        return "\n## " + title + "\n\n- " + String.join("\n- ", lines) + "\n";
    }

    private <T> T read(String path, TypeReference<T> type) throws IOException {
        try (InputStream content = new ClassPathResource(path).getInputStream()) {
            return jsonMapper.readValue(content, type);
        }
    }

}
