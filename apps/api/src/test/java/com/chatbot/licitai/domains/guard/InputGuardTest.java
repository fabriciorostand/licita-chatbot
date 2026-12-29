package com.chatbot.licitai.domains.guard;

import ai.djl.huggingface.tokenizers.Encoding;
import ai.djl.huggingface.tokenizers.HuggingFaceTokenizer;
import ai.onnxruntime.OnnxValue;
import ai.onnxruntime.OrtException;
import ai.onnxruntime.OrtSession;
import com.chatbot.licitai.configs.ai.InputGuardConfig;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.prompt.PromptTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@SpringJUnitConfig(classes = {InputGuardConfig.class, InputGuard.class}, initializers = ConfigDataApplicationContextInitializer.class)
class InputGuardTest {

    @Autowired
    private InputGuard inputGuard;

    @Autowired
    private PromptTemplate blockedMessageTemplate;

    @MockitoBean
    private HuggingFaceTokenizer tokenizer;

    @MockitoBean
    private OrtSession session;

    @BeforeEach
    void readsAnyText() {
        Encoding encoding = mock(Encoding.class);
        when(encoding.getIds()).thenReturn(new long[]{1, 2});
        when(encoding.getAttentionMask()).thenReturn(new long[]{1, 1});
        when(tokenizer.encode(anyString())).thenReturn(encoding);
    }

    @Test
    void turnsTheScoresOfTheModelIntoRisk() throws OrtException {
        modelAnswers(1, 1);
        assertThat(inputGuard.injectionRisk("texto")).isEqualTo(0.5);

        modelAnswers(2, 0);
        assertThat(inputGuard.injectionRisk("texto")).isCloseTo(0.12, within(0.01));
    }

    @Test
    void acceptsAnythingBelowTheLowestLimit() throws OrtException {
        modelFindsRiskOf(0.65);

        assertThat(inputGuard.blocks("texto")).isFalse();
        assertThat(inputGuard.blocksInCostSheet("texto")).isFalse();
    }

    @Test
    void blocksMessagesAndCostSheetsBeforeNamesAndPages() throws OrtException {
        modelFindsRiskOf(0.8);

        assertThat(inputGuard.blocks("texto")).isTrue();
        assertThat(inputGuard.blocksInCostSheet("texto")).isTrue();
        assertThat(inputGuard.blocksFileName("edital.pdf")).isFalse();
        assertThat(inputGuard.blocksInFile("texto")).isFalse();
    }

    @Test
    void blocksNamesBeforePages() throws OrtException {
        modelFindsRiskOf(0.95);

        assertThat(inputGuard.blocksFileName("edital.pdf")).isTrue();
        assertThat(inputGuard.blocksInFile("texto")).isFalse();
    }

    @Test
    void blocksPagesOnlyWithTheHighestRisk() throws OrtException {
        modelFindsRiskOf(0.99);

        assertThat(inputGuard.blocksInFile("texto")).isTrue();
    }

    @Test
    void checksTheFileNameTheWayTheAssistantReadsIt() throws OrtException {
        modelFindsRiskOf(0.1);

        inputGuard.blocksFileName("edital.pdf");

        verify(tokenizer).encode("Arquivo: edital.pdf");
    }

    @Test
    void tellsWhatToDoWhenTheMessageIsBlocked() {
        assertThat(blockedMessageTemplate.render()).isEqualTo("Não posso atender a esse pedido. "
                + "Posso ajudar com editais, custos, resultados e dúvidas sobre licitações. "
                + "Se foi um engano, reescreva a mensagem e, se havia arquivos, anexe-os de novo.");
    }

    private void modelFindsRiskOf(double risk) throws OrtException {
        modelAnswers(0, (float) Math.log(risk / (1 - risk)));
    }

    private void modelAnswers(float safe, float injection) throws OrtException {
        OnnxValue scores = mock(OnnxValue.class);
        OrtSession.Result result = mock(OrtSession.Result.class);
        when(scores.getValue()).thenReturn(new float[][]{{safe, injection}});
        when(result.get(0)).thenReturn(scores);
        when(session.run(anyMap())).thenReturn(result);
    }

}
