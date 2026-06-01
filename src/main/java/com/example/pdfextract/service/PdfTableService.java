package com.example.pdfextract.service;

import lombok.extern.slf4j.Slf4j;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import technology.tabula.ObjectExtractor;
import technology.tabula.Page;
import technology.tabula.RectangularTextContainer;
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
 * 1. 使用 Tabula-java 检测 PDF 中哪些页面既包含表格又包含指定关键字
 * 2. 使用 PDFBox 将满足条件的原始页面直接截取出来
 * 3. 拼接所有目标页面生成新的 PDF 文件（保留原始格式）
 */
@Slf4j
@Service
public class PdfTableService {

    private static final String KEYWORD = "合并资产负债表";

    /**
     * 从上传的 PDF 中识别同时包含表格和关键字的页面，截取并合并为新 PDF
     */
    public byte[] extractTablePagesToPdf(MultipartFile file) throws IOException {
        byte[] pdfBytes = file.getBytes();

        // 检测同时包含表格和关键字的页面（单次遍历，Tabula 统一处理）
        Set<Integer> targetPages = detectTablePagesWithKeyword(pdfBytes);
        log.info("同时满足表格+关键字'{}'的页面共 {} 个: {}", KEYWORD, targetPages.size(), targetPages);

        if (targetPages.isEmpty()) {
            throw new RuntimeException("未在 PDF 中检测到同时包含表格和关键字'" + KEYWORD + "'的页面");
        }

        // 从原始 PDF 中截取这些页面，拼接到新 PDF
        return mergePages(pdfBytes, targetPages);
    }

    /**
     * 使用 Tabula-java 检测 PDF 中同时包含表格和关键字的页码（1-based）
     * <p>
     * 单次遍历：提取表格的同时，在表格文本内容中搜索关键字
     */
    private Set<Integer> detectTablePagesWithKeyword(byte[] pdfBytes) throws IOException {
        Set<Integer> matchedPages = new TreeSet<>();

        try (PDDocument pdDocument = PDDocument.load(pdfBytes);
             ObjectExtractor oe = new ObjectExtractor(pdDocument)) {

            SpreadsheetExtractionAlgorithm sea = new SpreadsheetExtractionAlgorithm();

            int totalPages = pdDocument.getNumberOfPages();
            log.info("PDF 共 {} 页，开始逐页检测（表格 + 关键字'{}'）...", totalPages, KEYWORD);

            for (int pageNum = 1; pageNum <= totalPages; pageNum++) {
                try {
                    Page page = oe.extract(pageNum);

                    List<Table> tables = sea.extract(page);
                    if (tables.isEmpty()) {
                        continue;
                    }

                    // 表格存在，进一步检查表格文本中是否包含关键字
                    boolean keywordFound = containsKeywordInTables(tables, KEYWORD);
                    if (keywordFound) {
                        matchedPages.add(pageNum);
                        log.info("第 {} 页同时满足：包含表格({}个) + 关键字'{}'", pageNum, tables.size(), KEYWORD);
                    } else {
                        log.debug("第 {} 页包含表格但不含关键字'{}'", pageNum, KEYWORD);
                    }
                } catch (Exception e) {
                    log.warn("处理第 {} 页时出现异常: {}", pageNum, e.getMessage());
                }
            }
        }

        return matchedPages;
    }

    /**
     * 检查表格列表中的文本内容是否包含指定关键字
     */
    private boolean containsKeywordInTables(List<Table> tables, String keyword) {
        for (Table table : tables) {
            for (List row : table.getRows()) {
                for (Object cellObj : row) {
                    if (cellObj != null) {
                        String text = ((RectangularTextContainer) cellObj).getText();
                        if (text != null && text.contains(keyword)) {
                            return true;
                        }
                    }
                }
            }
        }
        return false;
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
