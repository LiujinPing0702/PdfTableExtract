package com.example.pdfextract.service;

import lombok.extern.slf4j.Slf4j;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import technology.tabula.ObjectExtractor;
import technology.tabula.Page;
import technology.tabula.Table;
import technology.tabula.extractors.SpreadsheetExtractionAlgorithm;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/**
 * PDF 表格页面提取与合并服务
 * <p>
 * 核心流程：
 * 1. 使用 Tabula-java 检测 PDF 中哪些页面包含表格
 * 2. 使用 PDFBox 将包含表格的原始页面直接截取出来
 * 3. 拼接所有表格页面生成新的 PDF 文件（保留原始格式）
 */
@Slf4j
@Service
public class PdfTableService {

    /**
     * 从上传的 PDF 中识别包含表格的页面，截取并合并为新 PDF
     */
    public byte[] extractTablePagesToPdf(MultipartFile file) throws IOException {
        byte[] pdfBytes = file.getBytes();

        // 1. 检测哪些页面包含表格
        Set<Integer> tablePages = detectTablePages(pdfBytes);
        log.info("共检测到 {} 个页面包含表格: {}", tablePages.size(), tablePages);

        if (tablePages.isEmpty()) {
            throw new RuntimeException("未在 PDF 中检测到任何包含表格的页面");
        }

        // 2. 从原始 PDF 中截取这些页面，拼接到新 PDF
        return mergePages(pdfBytes, tablePages);
    }

    /**
     * 使用 Tabula-java 检测 PDF 中包含表格的页码（1-based）
     */
    private Set<Integer> detectTablePages(byte[] pdfBytes) throws IOException {
        Set<Integer> tablePages = new TreeSet<>();

        try (PDDocument pdDocument = PDDocument.load(pdfBytes);
             ObjectExtractor oe = new ObjectExtractor(pdDocument)) {

            SpreadsheetExtractionAlgorithm sea = new SpreadsheetExtractionAlgorithm();

            int totalPages = pdDocument.getNumberOfPages();
            log.info("PDF 共 {} 页，开始逐页检测表格...", totalPages);

            for (int pageNum = 1; pageNum <= totalPages; pageNum++) {
                try {
                    Page page = oe.extract(pageNum);

                    List<Table> tables = sea.extract(page);
                    if (!tables.isEmpty()) {
                        tablePages.add(pageNum);
                        log.info("第 {} 页包含表格 (SpreadsheetExtractionAlgorithm 检测到 {} 个)", pageNum, tables.size());
                    }
                } catch (Exception e) {
                    log.warn("处理第 {} 页时出现异常: {}", pageNum, e.getMessage());
                }
            }
        }

        return tablePages;
    }

    /**
     * 从原始 PDF 中截取指定页面，合并为新 PDF
     */
    private byte[] mergePages(byte[] pdfBytes, Set<Integer> pageNumbers) throws IOException {
        try (PDDocument srcDoc = PDDocument.load(pdfBytes);
             PDDocument newDoc = new PDDocument()) {

            for (int pageNum : pageNumbers) {
                // PDFBox 页面索引从 0 开始
                PDPage page = srcDoc.getPage(pageNum - 1);
                // 将原始页面直接导入新文档，完整保留原始格式
                newDoc.importPage(page);
                log.info("已截取第 {} 页", pageNum);
            }

            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            newDoc.save(baos);
            log.info("新 PDF 生成完成，共 {} 页", newDoc.getNumberOfPages());
            return baos.toByteArray();
        }
    }
}
