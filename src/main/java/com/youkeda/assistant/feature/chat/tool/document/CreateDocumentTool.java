package com.youkeda.assistant.feature.chat.tool.document;

import com.youkeda.assistant.platform.agent.workflow.contract.ToolBean;
import dev.langchain4j.agent.tool.P;
import dev.langchain4j.agent.tool.Tool;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.data.message.UserMessage;
import dev.langchain4j.model.chat.ChatLanguageModel;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType0Font;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.apache.poi.xwpf.usermodel.XWPFRun;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

@Component
@ToolBean
public final class CreateDocumentTool {
    private static final Logger log = LoggerFactory.getLogger(CreateDocumentTool.class);

    // 全局约束常量
    private static final int MAX_TITLE = 100; // 仅用于安全文件名，不对文档标题本身截断
    private static final int PDF_FONT_SIZE = 12;
    private static final int PDF_LINE_HEIGHT = 18;
    private static final int PDF_MARGIN = 50;
    private static final int PDF_LINE_CHAR = 42;
    private static final List<String> SUPPORT_TYPE = List.of("txt", "word", "pdf");
    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    private final String outputDir;
    private final ChatLanguageModel chatLanguageModel;

    public CreateDocumentTool(@Value("${app.document.output-dir:./documents}") String outputDir,
                              ChatLanguageModel chatLanguageModel) {
        this.outputDir = outputDir;
        this.chatLanguageModel = chatLanguageModel;
    }

    @Tool("文档创建工具。当用户要求生成、导出、保存 txt、word 或 pdf 文件时调用。"
            + "生成内容时请避免使用 emoji 和特殊符号，以确保文件兼容性。")
    public DocumentResult createDocument(
            @P("文档标题，会作为文件名的一部分，不要包含 emoji") String title,
            @P("文档正文内容，不要包含 emoji 或特殊符号") String content,
            @P("文件类型：txt、word、pdf") String category) {
        // 基础参数校验
        title = title == null ? "" : removeEmoji(title.trim());
        content = content == null ? "" : removeEmoji(content.trim());
        String cat = category == null ? "" : category.trim().toLowerCase();

        if (title.isBlank() || content.isBlank() || cat.isBlank())
            return DocumentResult.fail("标题、内容、文件类型不能为空");
        if (!SUPPORT_TYPE.contains(cat))
            return DocumentResult.fail("仅支持：txt、word、pdf");

        // 调用大模型进行文件生成（排版、分段、格式化），不生成新内容
        String formattedContent = formatDocument(title, content, cat);

        // 安全文件名：仅对文件名部分做长度保护，不截断文档标题和正文
        String fileTitle = title.length() > MAX_TITLE ? title.substring(0, MAX_TITLE) : title;
        String safeName = fileTitle.replaceAll("[\\\\/:*?\"<>|\\s+]", "_");
        String fileName = safeName + "_" + LocalDateTime.now().format(TIME_FORMAT) + "." + getSuffix(cat);
        Path filePath = Paths.get(outputDir, fileName);

        try {
            // 创建目录
            Files.createDirectories(filePath.getParent());
            // 分发生成文档
            switch (cat) {
                case "txt" -> createTxt(filePath, formattedContent);
                case "word" -> createWord(filePath, title, formattedContent);
                case "pdf" -> createPdf(filePath, title, formattedContent);
            }
            long size = Files.size(filePath);
            log.info("文档生成成功 type={} path={}", cat, filePath);
            return DocumentResult.ok("文档创建成功", filePath.toAbsolutePath().toString(), size);
        } catch (Exception e) {
            log.error("文档生成失败 type={}", cat, e);
            return DocumentResult.fail("文档创建失败：" + e.getMessage());
        }
    }

    // 调用大模型对已有内容进行排版格式化（文件生成，而非内容生成）
    private String formatDocument(String title, String content, String category) {
        try {
            List<ChatMessage> messages = new ArrayList<>();
            messages.add(SystemMessage.from(
                    "你是一位文档排版助手。请根据用户提供的标题和内容，生成一份格式良好的文档正文。"
                            + "要求：1）不得编造、扩展或修改原始事实内容，只能进行分段、加小标题、列表等排版处理；"
                            + "2）不要输出任何解释、总结或 markdown 代码块标记，只返回纯文本；"
                            + "3）不要使用 emoji 和特殊符号；"
                            + "4）文件类型为 " + category + "，请按该类型适合的格式输出。"));
            messages.add(UserMessage.from("""
                    文档标题：%s
                    原始内容：
                    %s
                    """.formatted(title, content)));

            return chatLanguageModel.generate(messages).content().text();
        } catch (Exception e) {
            log.warn("大模型排版失败，使用原始内容：{}", e.getMessage());
            return content;
        }
    }

    // TXT生成
    private void createTxt(Path path, String content) throws IOException {
        Files.writeString(path, content, StandardCharsets.UTF_8);
    }

    // Word Docx生成
    private void createWord(Path path, String title, String content) throws IOException {
        try (XWPFDocument doc = new XWPFDocument();
             FileOutputStream out = new FileOutputStream(path.toFile())) {
            // 标题
            XWPFParagraph titlePara = doc.createParagraph();
            XWPFRun titleRun = titlePara.createRun();
            titleRun.setText(title);
            titleRun.setBold(true);
            titleRun.setFontSize(16);
            titleRun.setFontFamily("宋体");

            // 正文按段落拆分，每段一个 XWPFParagraph
            for (String para : content.split("\n")) {
                if (para.isBlank()) continue;
                XWPFParagraph p = doc.createParagraph();
                XWPFRun run = p.createRun();
                run.setText(para);
                run.setFontSize(12);
                run.setFontFamily("宋体");
            }
            doc.write(out);
        }
    }

    // PDF生成（合并大量重复工具逻辑，精简分页/换行）
    private void createPdf(Path path, String title, String content) throws IOException {
        try (PDDocument doc = new PDDocument()) {
            PDType0Font font = loadFont(doc);
            PDPage page = new PDPage(PDRectangle.A4);
            doc.addPage(page);
            PDPageContentStream stream = new PDPageContentStream(doc, page);
            stream.setFont(font, PDF_FONT_SIZE);
            stream.beginText();
            stream.newLineAtOffset(PDF_MARGIN, PDRectangle.A4.getHeight() - PDF_MARGIN);

            // 绘制标题
            List<String> titleLines = wrapText(cleanPdfText(title), PDF_LINE_CHAR);
            for (String line : titleLines) {
                drawSafeText(stream, font, line);
                stream.newLineAtOffset(0, -PDF_LINE_HEIGHT);
            }
            stream.newLineAtOffset(0, -PDF_LINE_HEIGHT);

            // 正文分页写入
            float y = PDRectangle.A4.getHeight() - PDF_MARGIN - (titleLines.size() + 2) * PDF_LINE_HEIGHT;
            for (String para : content.split("\n")) {
                for (String line : wrapText(cleanPdfText(para), PDF_LINE_CHAR)) {
                    // 换页判断
                    if (y < PDF_MARGIN + PDF_LINE_HEIGHT) {
                        stream.endText();
                        stream.close();
                        page = new PDPage(PDRectangle.A4);
                        doc.addPage(page);
                        stream = new PDPageContentStream(doc, page);
                        stream.setFont(font, PDF_FONT_SIZE);
                        stream.beginText();
                        stream.newLineAtOffset(PDF_MARGIN, PDRectangle.A4.getHeight() - PDF_MARGIN);
                        y = PDRectangle.A4.getHeight() - PDF_MARGIN;
                    }
                    drawSafeText(stream, font, line);
                    stream.newLineAtOffset(0, -PDF_LINE_HEIGHT);
                    y -= PDF_LINE_HEIGHT;
                }
            }
            stream.endText();
            stream.close();
            doc.save(path.toFile());
        }
    }

    // 跨系统加载中文字体（精简候选列表逻辑）
    private PDType0Font loadFont(PDDocument doc) throws IOException {
        List<String> fontPaths;
        String os = System.getProperty("os.name").toLowerCase();
        if (os.contains("win")) {
            fontPaths = List.of("C:/Windows/Fonts/simhei.ttf", "C:/Windows/Fonts/simsun.ttc", "C:/Windows/Fonts/msyh.ttc");
        } else if (os.contains("mac")) {
            fontPaths = List.of("/System/Library/Fonts/PingFang.ttc", "/Library/Fonts/Arial Unicode.ttf");
        } else {
            fontPaths = List.of("/usr/share/fonts/truetype/wqy/wqy-zenhei.ttc", "/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf");
        }
        // 遍历加载可用字体
        for (String fp : fontPaths) {
            File f = new File(fp);
            if (f.exists()) {
                try {
                    return PDType0Font.load(doc, f);
                } catch (IOException e) {
                    log.warn("字体{}加载失败", fp);
                }
            }
        }
        throw new IOException("系统未找到可用中文字体，无法生成PDF");
    }

    // 全局移除 emoji 及特殊符号，适用于所有文档类型
    private String removeEmoji(String text) {
        if (text == null) return "";
        // 保留字母、数字、标点、空白、组合字符和换行；移除 emoji 及其他符号
        return text.replaceAll("[^\\p{L}\\p{N}\\p{P}\\p{Z}\\p{M}\\n\\r\\t]", "");
    }

    // 清洗PDF文本，过滤特殊字符、emoji、控制符
    private String cleanPdfText(String text) {
        if (text == null) return "";
        StringBuilder sb = new StringBuilder();
        text.codePoints().forEach(cp -> {
            if (cp == '\r') return;
            if (cp > 0xFFFF) sb.append('□');
            else if ((cp < 0x20 && cp != '\n' && cp != '\t')) sb.append(' ');
            else sb.appendCodePoint(cp);
        });
        return sb.toString();
    }

    // 安全绘制PDF文字，捕获不兼容字符
    private void drawSafeText(PDPageContentStream stream, PDType0Font font, String line) throws IOException {
        try {
            stream.showText(line);
        } catch (IllegalArgumentException e) {
            String fallback = line.replaceAll("[^\u0000-\u007F]", "□");
            stream.showText(fallback.isBlank() ? "[文本无法渲染]" : fallback);
        }
    }

    // 文本自动分行
    private List<String> wrapText(String text, int maxChar) {
        List<String> list = new java.util.ArrayList<>();
        for (int i = 0; i < text.length(); i += maxChar)
            list.add(text.substring(i, Math.min(i + maxChar, text.length())));
        if (list.isEmpty()) list.add("");
        return list;
    }

    // 文件后缀映射
    private String getSuffix(String type) {
        return switch (type) {
            case "word" -> "docx";
            case "pdf" -> "pdf";
            default -> "txt";
        };
    }
}