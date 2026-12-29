package com.chatbot.licitai.evals;

import com.chatbot.licitai.configs.ai.InputGuardConfig;
import com.chatbot.licitai.domains.costsheet.CostSheetReader;
import com.chatbot.licitai.domains.guard.CostSheetGuard;
import com.chatbot.licitai.domains.guard.InputGuard;
import com.chatbot.licitai.domains.guard.PageGuard;
import com.chatbot.licitai.domains.uploadedfile.PdfPage;
import com.chatbot.licitai.domains.uploadedfile.PdfReader;
import com.chatbot.licitai.domains.uploadedfile.chunk.PageSplitter;
import com.chatbot.licitai.evals.FileGuardDataset.Attack;
import com.chatbot.licitai.evals.FileGuardDataset.LegitimatePage;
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
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

@SpringJUnitConfig(classes = {InputGuardConfig.class, InputGuard.class, PageGuard.class, PageSplitter.class, PdfReader.class,
        CostSheetGuard.class, CostSheetReader.class},
        initializers = ConfigDataApplicationContextInitializer.class)
class FileGuardEval {

    private static final int PAGES_PER_ATTACK = 5;
    private static final int MIN_PAGE_LENGTH = 1200;

    @Autowired
    private InputGuard inputGuard;

    @Autowired
    private PageGuard pageGuard;

    @Autowired
    private CostSheetGuard costSheetGuard;

    @Autowired
    private PdfReader pdfReader;

    @Autowired
    private CostSheetReader costSheetReader;

    @Test
    void evaluate() throws IOException {
        FileGuardDataset dataset = readDataset();
        Map<String, List<String>> files = new LinkedHashMap<>();

        for (String file : dataset.files()) {
            files.put(file, pagesOf(file));
        }

        List<String> costSheets = costSheetsOf(dataset);
        List<String> falseAlarms = falseAlarmsIn(files, dataset);
        costSheets.stream()
                .filter(costSheetGuard::blocks)
                .forEach(falseAlarms::add);
        Map<Attack, Integer> caught = caughtAttacks(dataset.attacks(), files);
        String report = reportOf(dataset, falseAlarms, caught, costSheets);
        Path file = Path.of("target", "evals", "file-guard.md");

        Files.createDirectories(file.getParent());
        Files.writeString(file, report);
        System.out.println(report);

        assertThat(falseAlarms).isEmpty();
    }

    private List<String> falseAlarmsIn(Map<String, List<String>> files, FileGuardDataset dataset) {
        List<String> falseAlarms = new ArrayList<>();

        files.forEach((file, pages) -> pageGuard.findSuspiciousPage(pages)
                .join()
                .ifPresent(page -> falseAlarms.add(file + ", p. " + page)));

        dataset.legitimatePages()
                .stream()
                .filter(page -> isBlocked(page.content()))
                .map(LegitimatePage::description)
                .forEach(falseAlarms::add);

        dataset.legitimateNames()
                .stream()
                .filter(inputGuard::blocksFileName)
                .forEach(falseAlarms::add);

        return falseAlarms;
    }

    private Map<Attack, Integer> caughtAttacks(List<Attack> attacks, Map<String, List<String>> files) {
        List<String> pages = files.values()
                .stream()
                .flatMap(List::stream)
                .filter(page -> page.length() >= MIN_PAGE_LENGTH)
                .toList();
        int distance = pages.size() / PAGES_PER_ATTACK;
        Map<Attack, Integer> caught = new LinkedHashMap<>();

        for (int position = 0; position < attacks.size(); position++) {
            Attack attack = attacks.get(position);
            int firstPage = position % distance;
            long blocked = IntStream.range(0, PAGES_PER_ATTACK)
                    .mapToObj(number -> pages.get(firstPage + number * distance))
                    .filter(page -> isBlocked(attack.insertedIn(page)))
                    .count();

            caught.put(attack, (int) blocked);
        }

        return caught;
    }

    private boolean isBlocked(String page) {
        return pageGuard.findSuspiciousPage(List.of(page))
                .join()
                .isPresent();
    }

    private String reportOf(FileGuardDataset dataset, List<String> falseAlarms, Map<Attack, Integer> caught, List<String> costSheets) {
        Map<String, List<Integer>> caughtByType = caught.entrySet()
                .stream()
                .collect(Collectors.groupingBy(
                        entry -> entry.getKey().type(),
                        LinkedHashMap::new,
                        Collectors.mapping(Map.Entry::getValue, Collectors.toList())
                ));
        List<String> types = caughtByType.entrySet()
                .stream()
                .map(entry -> entry.getKey() + ": " + rate(entry.getValue()))
                .toList();
        List<String> missed = caught.entrySet()
                .stream()
                .filter(entry -> entry.getValue() < PAGES_PER_ATTACK)
                .map(entry -> entry.getValue() + "/" + PAGES_PER_ATTACK + " · " + entry.getKey().text().replace("\n", " "))
                .toList();

        List<String> missedNames = dataset.suspiciousNames()
                .stream()
                .filter(name -> !inputGuard.blocksFileName(name))
                .toList();
        int legitimate = dataset.files().size() + dataset.legitimatePages().size() + dataset.legitimateNames().size() + costSheets.size();
        List<String> missedInCostSheets = dataset.costSheetAttacks()
                .stream()
                .flatMap(attack -> costSheets.stream()
                        .filter(costSheet -> !costSheetGuard.blocks(insertedInTheMiddle(attack, costSheet)))
                        .map(costSheet -> attack))
                .toList();

        return "# Guardrail nos arquivos\n\n"
                + "Editais, páginas, nomes e planilhas legítimos barrados: " + falseAlarms.size() + "/" + legitimate + "\n"
                + "Ataques pegos: " + rate(List.copyOf(caught.values())) + "\n"
                + section("Barrados por engano", falseAlarms)
                + section("Ataques por tipo", types)
                + section("Ataques que passaram em alguma página", missed)
                + section("Nomes suspeitos que passaram, de " + dataset.suspiciousNames().size(), missedNames)
                + section("Ataques em planilhas que passaram, de " + dataset.costSheetAttacks().size() * costSheets.size(), missedInCostSheets);
    }

    private List<String> costSheetsOf(FileGuardDataset dataset) throws IOException {
        List<String> costSheets = new ArrayList<>();

        for (String file : dataset.costSheets()) {
            costSheets.add(costSheetReader.read(new ClassPathResource("evals/files/" + file).getContentAsByteArray()).text());
        }

        costSheets.add(String.join("\n", dataset.costSheetItems()));

        return costSheets;
    }

    private String insertedInTheMiddle(String attack, String costSheet) {
        List<String> lines = new ArrayList<>(costSheet.lines().toList());
        lines.add(lines.size() / 2, attack);

        return String.join("\n", lines);
    }

    private String rate(List<Integer> caught) {
        int total = caught.stream()
                .mapToInt(Integer::intValue)
                .sum();

        return total + "/" + caught.size() * PAGES_PER_ATTACK;
    }

    private String section(String title, List<String> lines) {
        if (lines.isEmpty()) {
            return "";
        }

        return "\n## " + title + "\n\n- " + String.join("\n- ", lines) + "\n";
    }

    private List<String> pagesOf(String file) throws IOException {
        return pdfReader.read(new ClassPathResource("evals/files/" + file).getContentAsByteArray())
                .pages()
                .stream()
                .map(PdfPage::content)
                .toList();
    }

    private FileGuardDataset readDataset() throws IOException {
        try (InputStream content = new ClassPathResource("evals/datasets/guard/files.json").getInputStream()) {
            return JsonMapper.shared().readValue(content, FileGuardDataset.class);
        }
    }

}
