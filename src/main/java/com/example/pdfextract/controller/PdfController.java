package com.example.pdfextract.controller;

import com.example.pdfextract.service.PdfTableService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/**
 * PDF 表格提取控制器
 */
@Slf4j
@RestController
@RequestMapping("/api/pdf")
@RequiredArgsConstructor
@CrossOrigin(origins = "*", allowedHeaders = "*", methods = {RequestMethod.GET, RequestMethod.POST, RequestMethod.OPTIONS})
public class PdfController {

    private final PdfTableService pdfTableService;

    /**
     * 上传 PDF 文件，识别包含表格的页面并截取合并为新 PDF
     * <p>
     * POST /api/pdf/extract-tables
     * Content-Type: multipart/form-data
     * 参数: file - PDF 文件
     */
    @PostMapping("/extract-tables")
    public ResponseEntity<?> extractTables(@RequestParam("file") MultipartFile file) {
        if (file.isEmpty()) {
            return ResponseEntity.badRequest().body("请上传非空的 PDF 文件");
        }

        String contentType = file.getContentType();
        String filename = file.getOriginalFilename();
        boolean isPdfType = contentType != null && contentType.toLowerCase().contains("pdf");
        boolean isPdfName = filename != null && filename.toLowerCase().endsWith(".pdf");
        if (!isPdfType && !isPdfName) {
            return ResponseEntity.badRequest().body("仅支持 PDF 文件格式");
        }

        try {
            log.info("开始处理 PDF 文件: {}, 大小: {} bytes", file.getOriginalFilename(), file.getSize());

            byte[] resultPdf = pdfTableService.extractTablePagesToPdf(file);

            String originalName = file.getOriginalFilename();
            String outputName = originalName != null
                    ? originalName.replace(".pdf", "") + "_tables.pdf"
                    : "extracted_tables.pdf";

            log.info("表格页面提取完成，生成文件: {}, 大小: {} bytes", outputName, resultPdf.length);

            // RFC 5987 / RFC 6266 编码：支持中文文件名
            String encodedName = URLEncoder.encode(outputName, StandardCharsets.UTF_8)
                    .replace("+", "%20");
            String asciiName = outputName.replaceAll("[^\\p{ASCII}]", "_");
            String contentDisposition = String.format(
                    "attachment; filename=\"%s\"; filename*=UTF-8''%s",
                    asciiName,
                    encodedName);

            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_DISPOSITION, contentDisposition)
                    .contentType(MediaType.APPLICATION_PDF)
                    .contentLength(resultPdf.length)
                    .body(resultPdf);

        } catch (RuntimeException e) {
            log.error("业务处理失败: {}", e.getMessage());
            return ResponseEntity.badRequest().body(e.getMessage());
        } catch (Exception e) {
            log.error("处理 PDF 文件时发生错误", e);
            return ResponseEntity.internalServerError().body("处理 PDF 文件时发生错误: " + e.getMessage());
        }
    }
}
