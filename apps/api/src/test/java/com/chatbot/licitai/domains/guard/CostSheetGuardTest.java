package com.chatbot.licitai.domains.guard;

import com.chatbot.licitai.domains.uploadedfile.chunk.PageSplitter;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CostSheetGuardTest {

    private static final String ITEMS = "Licença de software\n".repeat(80);

    private final InputGuard inputGuard = mock(InputGuard.class);
    private final CostSheetGuard costSheetGuard = new CostSheetGuard(inputGuard, new PageSplitter());

    @Test
    void checksTheCellsTogether() {
        assertThat(costSheetGuard.blocks("Técnico de suporte\nLicença de software")).isFalse();

        verify(inputGuard).blocksInCostSheet("Técnico de suporte\nLicença de software");
    }

    @Test
    void checksAllThePassages() {
        when(inputGuard.blocksInCostSheet(contains("Trecho suspeito"))).thenReturn(true);

        assertThat(costSheetGuard.blocks(ITEMS)).isFalse();
        assertThat(costSheetGuard.blocks(ITEMS + "Trecho suspeito")).isTrue();
    }

}
