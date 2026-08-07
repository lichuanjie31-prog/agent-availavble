package com.youkeda.assistant.infrastructure.qwen.service;

import com.youkeda.assistant.infrastructure.qwen.service.PdfOcrService;
import com.youkeda.assistant.infrastructure.qwen.service.QwenTtsService;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class QwenDocumentParserAdapterTest {

    @Test
    void keepsPdfBoxTextWhenItIsReadable() throws Exception {
        PdfOcrService ocr = mock(PdfOcrService.class);
        byte[] pdf;
        try (PDDocument document = new PDDocument();
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            PDPage page = new PDPage();
            document.addPage(page);
            try (PDPageContentStream content = new PDPageContentStream(document, page)) {
                content.beginText();
                content.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12);
                content.newLineAtOffset(50, 700);
                content.showText("Average Score: 90");
                content.endText();
            }
            document.save(output);
            pdf = output.toByteArray();
        }
        QwenDocumentParserAdapter parser = new QwenDocumentParserAdapter(
                mock(QwenTtsService.class), ocr, true, 20);

        assertEquals("Average Score: 90", parser.parsePdf(pdf));
        verifyNoInteractions(ocr);
    }

    @Test
    void usesOcrWhenPdfPageHasNoExtractableText() throws Exception {
        PdfOcrService ocr = mock(PdfOcrService.class);
        QwenTtsService tts = mock(QwenTtsService.class);
        byte[] pdf;
        try (PDDocument document = new PDDocument();
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            document.addPage(new PDPage());
            document.save(output);
            pdf = output.toByteArray();
        }
        when(ocr.recognizePage(org.mockito.ArgumentMatchers.any(PDDocument.class),
                org.mockito.ArgumentMatchers.eq(0))).thenReturn("中文成绩单");
        QwenDocumentParserAdapter parser = new QwenDocumentParserAdapter(tts, ocr, true, 20);

        assertEquals("中文成绩单", parser.parsePdf(pdf));
        verify(ocr).recognizePage(org.mockito.ArgumentMatchers.any(PDDocument.class),
                org.mockito.ArgumentMatchers.eq(0));
    }

    @Test
    void detectsTypicalBrokenUnicodeOutput() {
        assertTrue(QwenDocumentParserAdapter.needsOcr("鏂囦欢瑙ｆ瀽澶辫触锛銆"));
        assertTrue(QwenDocumentParserAdapter.needsOcr("\ufffd\ufffd\ufffd"));
        assertFalse(QwenDocumentParserAdapter.needsOcr("这是一份正常的中文成绩单，Average Score: 90"));
    }
}
