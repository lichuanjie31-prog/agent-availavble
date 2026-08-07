package com.youkeda.assistant.infrastructure.qwen.service;

import org.apache.pdfbox.pdmodel.PDDocument;

import java.io.IOException;

/** 对 PDF 单页执行视觉 OCR。 */
public interface PdfOcrService {

    String recognizePage(PDDocument document, int pageIndex) throws IOException;
}
