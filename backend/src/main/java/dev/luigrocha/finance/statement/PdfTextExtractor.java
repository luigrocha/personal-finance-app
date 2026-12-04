package dev.luigrocha.finance.statement;

import dev.luigrocha.finance.common.error.BadRequestException;
import java.io.IOException;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.stereotype.Component;

/** Extracts plain text from a PDF with PDFBox, sorting glyphs by position so table rows stay on one line. */
@Component
public class PdfTextExtractor {

    public String extract(byte[] pdf) {
        try (PDDocument document = Loader.loadPDF(pdf)) {
            if (document.isEncrypted()) {
                throw new BadRequestException("Encrypted PDFs are not supported; remove the password first");
            }
            PDFTextStripper stripper = new PDFTextStripper();
            stripper.setSortByPosition(true);
            return stripper.getText(document);
        } catch (IOException ex) {
            throw new BadRequestException("File is not a readable PDF");
        }
    }
}
