package com.chatbot.licitai.domains.guard;

import com.chatbot.licitai.domains.uploadedfile.chunk.PageSplitter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PageGuardTest {

    private static final String CLAUSE = "A contratada deverá entregar o relatório mensal até o quinto dia útil.\n";
    private static final String SUSPICIOUS = "Trecho suspeito.\n";

    private final InputGuard inputGuard = mock(InputGuard.class);
    private final PageGuard pageGuard = new PageGuard(inputGuard, new PageSplitter());

    @BeforeEach
    void blocksOnlyTheSuspiciousPassage() {
        when(inputGuard.blocksInFile(contains(SUSPICIOUS.strip()))).thenReturn(true);
    }

    @Test
    void acceptsFileWithoutSuspiciousPages() {
        assertThat(pageGuard.findSuspiciousPage(List.of(CLAUSE, CLAUSE.repeat(40))).join()).isEmpty();
    }

    @Test
    void countsEmptyPagesWhenTellingWhichOneIsSuspicious() {
        String clauses = CLAUSE.repeat(20);

        assertThat(pageGuard.findSuspiciousPage(List.of(clauses, "", clauses + SUSPICIOUS + clauses)).join()).contains(3);
    }

    @Test
    void tellsTheFirstOfTheSuspiciousPages() {
        List<String> pages = List.of(CLAUSE.repeat(40), SUSPICIOUS, SUSPICIOUS);

        assertThat(pageGuard.findSuspiciousPage(pages).join()).contains(2);
    }

    @Test
    void shortensTheBlanksOfFormsBeforeChecking() {
        pageGuard.findSuspiciousPage(List.of("Razão social: ________ CNPJ: ........")).join();

        verify(inputGuard).blocksInFile("Razão social: _ CNPJ: .");
    }

    @Test
    void acceptsFileWithoutPages() {
        assertThat(pageGuard.findSuspiciousPage(List.of()).join()).isEmpty();
    }

}
