package com.chatbot.licitai.domains.uploadedfile;

import com.chatbot.licitai.exceptions.InvalidPdfException;
import com.chatbot.licitai.exceptions.PdfTooLargeException;
import com.chatbot.licitai.exceptions.PdfWithoutTextException;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDDocumentInformation;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

@Component
public class PdfReader {

    private static final int MAX_PAGES = 500;
    private static final int MAX_CHARACTERS = 1_200_000;

    public PdfDocument read(byte[] content) {
        PdfDocument document = load(content);

        if (document.pages().stream().allMatch(page -> page.content().isBlank())) {
            throw new PdfWithoutTextException("O PDF não tem texto selecionável");
        }

        return document;
    }

    private PdfDocument load(byte[] content) {
        try (PDDocument document = Loader.loadPDF(content)) {
            if (document.getNumberOfPages() > MAX_PAGES) {
                throw new PdfTooLargeException("O PDF passou do limite de " + MAX_PAGES + " páginas");
            }

            LimitedTextStripper stripper = new LimitedTextStripper(MAX_CHARACTERS);
            List<PdfPage> pages = new ArrayList<>();

            for (int number = 1; number <= document.getNumberOfPages(); number++) {
                pages.add(new PdfPage(number, stripper.textOf(document, number)));
            }

            return new PdfDocument(pages, createdAt(document.getDocumentInformation()));
        } catch (IOException exception) {
            throw new InvalidPdfException("O arquivo não pôde ser lido como PDF", exception);
        }
    }

    private Instant createdAt(PDDocumentInformation information) {
        Calendar date = information.getCreationDate() != null ? information.getCreationDate() : information.getModificationDate();

        return date == null ? null : date.toInstant();
    }

}
