package com.chatbot.licitai.domains.uploadedfile;

import com.chatbot.licitai.exceptions.InvalidPdfException;
import com.chatbot.licitai.exceptions.PdfTooLargeException;
import com.chatbot.licitai.exceptions.PdfWithoutTextException;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Collections;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PdfReaderTest {

    private final PdfReader pdfReader = new PdfReader();

    @Test
    void readsTextOfEachPage() throws IOException {
        List<PdfPage> pages = pdfReader.read(TestPdf.withPages("Objeto da licitação", "Prazo de vigência")).pages();

        assertThat(pages).containsExactly(
                new PdfPage(1, "Objeto da licitação"),
                new PdfPage(2, "Prazo de vigência")
        );
    }

    @Test
    void separatesLinesTheSameWayOnAnySystem() throws IOException {
        List<PdfPage> pages = pdfReader.read(TestPdf.withPages("Objeto\nPrazo")).pages();

        assertThat(pages).containsExactly(new PdfPage(1, "Objeto\nPrazo"));
    }

    @Test
    void keepsPageWithoutTextEmpty() throws IOException {
        List<PdfPage> pages = pdfReader.read(TestPdf.withPages("Edital", "", "Anexo I")).pages();

        assertThat(pages).extracting(PdfPage::content).containsExactly("Edital", "", "Anexo I");
    }

    @Test
    void readsTheCreationDateOfThePdf() throws IOException {
        Instant creation = Instant.parse("2026-03-20T14:12:40Z");

        assertThat(pdfReader.read(TestPdf.createdAt(creation, "Edital")).createdAt()).isEqualTo(creation);
        assertThat(pdfReader.read(TestPdf.withPages("Edital")).createdAt()).isNull();
    }

    @Test
    void rejectsPdfWithoutAnyText() throws IOException {
        byte[] scanned = TestPdf.withPages("", "");

        assertThatThrownBy(() -> pdfReader.read(scanned)).isInstanceOf(PdfWithoutTextException.class);
    }

    @Test
    void rejectsPdfWithTooManyPages() throws IOException {
        byte[] pages = TestPdf.withPages(Collections.nCopies(501, "Edital").toArray(String[]::new));

        assertThatThrownBy(() -> pdfReader.read(pages)).isInstanceOf(PdfTooLargeException.class);
    }

    @Test
    void rejectsPdfWithTooMuchText() throws IOException {
        String half = "a".repeat(600_000);
        byte[] text = TestPdf.withPages(half, half, "a");

        assertThatThrownBy(() -> pdfReader.read(text)).isInstanceOf(PdfTooLargeException.class);
    }

    @Test
    void rejectsFileThatIsNotPdf() {
        byte[] text = "Edital em texto puro".getBytes(StandardCharsets.UTF_8);

        assertThatThrownBy(() -> pdfReader.read(text)).isInstanceOf(InvalidPdfException.class);
    }

}
