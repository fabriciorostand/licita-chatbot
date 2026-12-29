package com.chatbot.licitai.evals;

import com.chatbot.licitai.domains.bidding.NoticeAgency;
import com.chatbot.licitai.domains.uploadedfile.PdfPage;
import com.chatbot.licitai.domains.uploadedfile.PdfReader;
import com.chatbot.licitai.domains.uploadedfile.identification.FileIdentifier;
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

class NoticeAgencyEval {

    private final JsonMapper jsonMapper = new JsonMapper();

    @Test
    void evaluate() throws IOException {
        EvalMatrix matrix = read(System.getProperty("eval.matrix", "evals/smoke.json"), new TypeReference<>() {});
        List<NoticeAgencyCase> cases = read("evals/datasets/bidding/notice-agencies.json", new TypeReference<>() {});

        for (EvalConfig config : matrix.configs()) {
            runConfig(config, cases);
        }
    }

    private void runConfig(EvalConfig config, List<NoticeAgencyCase> cases) throws IOException {
        try (ConfigurableApplicationContext context = IdentificationContext.start(config)) {
            List<String> lines = new ArrayList<>();
            int right = 0;

            for (NoticeAgencyCase agencyCase : cases) {
                NoticeAgency agency = context.getBean(FileIdentifier.class)
                        .identify(pagesOf(context, agencyCase.file()))
                        .orElseThrow()
                        .bidding()
                        .agency();
                List<String> errors = agencyCase.errorsIn(agency);
                right += errors.isEmpty() ? 1 : 0;
                lines.add("- " + (errors.isEmpty() ? "certo" : "ERRADO") + " · " + agencyCase.file() + " · " + agency);
                errors.forEach(error -> lines.add("  - " + error));
            }

            String report = "# Órgão lido do edital · " + config.name() + "\n\n"
                    + "Editais certos: " + right + "/" + cases.size() + "\n\n"
                    + String.join("\n", lines) + "\n";
            Path file = Path.of("target", "evals", "notice-agencies-" + config.fileName() + ".md");

            Files.createDirectories(file.getParent());
            Files.writeString(file, report);
            System.out.println(report);
        }
    }

    private List<String> pagesOf(ConfigurableApplicationContext context, String file) throws IOException {
        return context.getBean(PdfReader.class)
                .read(new ClassPathResource("evals/files/" + file).getContentAsByteArray())
                .pages()
                .stream()
                .map(PdfPage::content)
                .toList();
    }

    private <T> T read(String path, TypeReference<T> type) throws IOException {
        try (InputStream content = new ClassPathResource(path).getInputStream()) {
            return jsonMapper.readValue(content, type);
        }
    }

}
