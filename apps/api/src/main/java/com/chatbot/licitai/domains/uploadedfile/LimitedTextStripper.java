package com.chatbot.licitai.domains.uploadedfile;

import com.chatbot.licitai.exceptions.PdfTooLargeException;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.pdfbox.text.TextPosition;

import java.io.IOException;

class LimitedTextStripper extends PDFTextStripper {

    private final int maxCharacters;
    private int characters;

    LimitedTextStripper(int maxCharacters) {
        this.maxCharacters = maxCharacters;
        setLineSeparator("\n");
    }

    String textOf(PDDocument document, int pageNumber) throws IOException {
        setStartPage(pageNumber);
        setEndPage(pageNumber);

        return getText(document).strip();
    }

    @Override
    protected void processTextPosition(TextPosition text) {
        characters += text.getUnicode().length();

        if (characters > maxCharacters) {
            throw new PdfTooLargeException("O PDF passou do limite de " + maxCharacters + " caracteres");
        }

        super.processTextPosition(text);
    }

}
