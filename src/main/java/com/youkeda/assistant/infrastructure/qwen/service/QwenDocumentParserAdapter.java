package com.youkeda.assistant.infrastructure.qwen.service;

import com.youkeda.assistant.platform.knowledge.rag.DocumentParserPort;
import com.youkeda.assistant.infrastructure.qwen.service.PdfOcrService;
import com.youkeda.assistant.infrastructure.qwen.service.QwenTtsService;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.apache.poi.xslf.usermodel.XMLSlideShow;
import org.apache.poi.xslf.usermodel.XSLFShape;
import org.apache.poi.xslf.usermodel.XSLFTextShape;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

@Service
public class QwenDocumentParserAdapter implements DocumentParserPort {

    private static final Logger log =
            LoggerFactory.getLogger(QwenDocumentParserAdapter.class);

    /** 音频文件通过千问 ASR 转换为文本。 */
    private final QwenTtsService qwenTtsService;
    private final PdfOcrService pdfOcrService;
    private final boolean pdfOcrEnabled;
    private final int pdfOcrMaxPages;

    public QwenDocumentParserAdapter(QwenTtsService qwenTtsService,
                                PdfOcrService pdfOcrService,
                                @Value("${qwen.pdf-ocr-enabled:true}") boolean pdfOcrEnabled,
                                @Value("${qwen.pdf-ocr-max-pages:20}") int pdfOcrMaxPages) {
        this.qwenTtsService = qwenTtsService;
        this.pdfOcrService = pdfOcrService;
        this.pdfOcrEnabled = pdfOcrEnabled;
        this.pdfOcrMaxPages = pdfOcrMaxPages;
    }

    @Override
    public String extractText(String fileName, byte[] fileBytes) {
        if (fileName == null || !fileName.contains(".")) {
            throw new IllegalArgumentException("无法识别文件类型");
        }
        String ext = fileName.substring(fileName.lastIndexOf('.') + 1).toLowerCase();
        try {
            return switch (ext) {
                case "txt", "md", "csv" -> new String(fileBytes, StandardCharsets.UTF_8);
                case "pdf" -> parsePdf(fileBytes);
                case "docx" -> parseDocx(fileBytes);
                case "xlsx" -> parseXlsx(fileBytes);
                case "pptx" -> parsePptx(fileBytes);
                case "mp3", "wav", "m4a", "aac" -> qwenTtsService.asr(fileBytes, ext);
                default -> throw new IllegalArgumentException("不支持的文件类型: " + ext);
            };
        } catch (Exception e) {
            log.error("文件解析失败: fileName={}", fileName, e);
            throw new IllegalStateException("文件解析失败: " + e.getMessage(), e);
        }
    }

    public String parsePdf(byte[] bytes) throws IOException {
        try (PDDocument doc = Loader.loadPDF(bytes)) {
            if (doc.getNumberOfPages() > 100) {
                throw new IOException("PDF 页数超过 100 页限制");
            }
            List<String> pages = new ArrayList<>(doc.getNumberOfPages());
            int ocrPageCount = 0;
            for (int pageIndex = 0; pageIndex < doc.getNumberOfPages(); pageIndex++) {
                String extracted = extractPdfPage(doc, pageIndex);
                if (needsOcr(extracted)) {
                    if (!pdfOcrEnabled) {
                        throw new IOException("第 " + (pageIndex + 1)
                                + " 页没有可用文本，请启用 qwen.pdf-ocr-enabled");
                    }
                    if (++ocrPageCount > pdfOcrMaxPages) {
                        throw new IOException("需要 OCR 的页面超过 " + pdfOcrMaxPages
                                + " 页，请调大 qwen.pdf-ocr-max-pages");
                    }
                    log.info("PDF 第 {} 页文本为空或疑似乱码，改用视觉 OCR", pageIndex + 1);
                    extracted = pdfOcrService.recognizePage(doc, pageIndex);
                }
                if (!extracted.isBlank()) {
                    pages.add(extracted.trim());
                }
            }
            if (pages.isEmpty()) {
                throw new IOException("PDF 中没有识别到文字");
            }
            return String.join("\n\n", pages);
        }
    }

    private static String extractPdfPage(PDDocument document, int pageIndex) throws IOException {
        PDFTextStripper stripper = new PDFTextStripper();
        stripper.setStartPage(pageIndex + 1);
        stripper.setEndPage(pageIndex + 1);
        return stripper.getText(document);
    }

    static boolean needsOcr(String text) {
        if (text == null || text.isBlank()) {
            return true;
        }
        int visible = 0;
        int invalid = 0;
        int mojibakeMarkers = 0;
        String markers = "锛銆鈥鏂浠绔璇缁鍙鎴鐨勪腑";
        for (int offset = 0; offset < text.length();) {
            int codePoint = text.codePointAt(offset);
            offset += Character.charCount(codePoint);
            if (!Character.isWhitespace(codePoint)) {
                visible++;
            }
            if (codePoint == 0xfffd
                    || Character.getType(codePoint) == Character.PRIVATE_USE
                    || (Character.isISOControl(codePoint) && !Character.isWhitespace(codePoint))) {
                invalid++;
            }
            if (codePoint <= Character.MAX_VALUE
                    && markers.indexOf((char) codePoint) >= 0) {
                mojibakeMarkers++;
            }
        }
        if (visible == 0 || invalid * 20 >= visible) {
            return true;
        }
        return mojibakeMarkers >= 3 && mojibakeMarkers * 8 >= visible;
    }

    public String parseDocx(byte[] bytes) throws IOException {
        try (XWPFDocument doc = new XWPFDocument(new ByteArrayInputStream(bytes))) {
            return doc.getParagraphs().stream()
                    .map(XWPFParagraph::getText)
                    .collect(Collectors.joining("\n"));
        }
    }

    public String parseXlsx(byte[] bytes) throws IOException {
        StringBuilder text = new StringBuilder();
        DataFormatter formatter = new DataFormatter();
        try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(bytes))) {
            for (Sheet sheet : workbook) {
                text.append("\n## 工作表: ").append(sheet.getSheetName()).append('\n');
                for (Row row : sheet) {
                    row.forEach(cell -> text.append(formatter.formatCellValue(cell)).append('\t'));
                    text.append('\n');
                }
            }
        }
        return text.toString().trim();
    }

    public String parsePptx(byte[] bytes) throws IOException {
        StringBuilder text = new StringBuilder();
        try (XMLSlideShow slideShow = new XMLSlideShow(new ByteArrayInputStream(bytes))) {
            for (int index = 0; index < slideShow.getSlides().size(); index++) {
                text.append("\n## 第 ").append(index + 1).append(" 页\n");
                for (XSLFShape shape : slideShow.getSlides().get(index).getShapes()) {
                    if (shape instanceof XSLFTextShape textShape
                            && !textShape.getText().isBlank()) {
                        text.append(textShape.getText()).append('\n');
                    }
                }
            }
        }
        return text.toString().trim();
    }
}
