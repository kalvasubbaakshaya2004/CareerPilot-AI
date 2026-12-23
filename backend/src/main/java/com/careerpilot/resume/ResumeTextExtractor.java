package com.careerpilot.resume;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.xwpf.extractor.XWPFWordExtractor;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

@Component
public class ResumeTextExtractor {

    public String extractText(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("Uploaded file is empty.");
        }
        String original = file.getOriginalFilename() == null ? "" : file.getOriginalFilename().trim();
        if (original.contains("..") || original.contains("/") || original.contains("\\")) {
            throw new IllegalArgumentException("Invalid resume filename.");
        }
        String fileName = original.toLowerCase(Locale.ROOT);
        try {
            byte[] bytes = file.getBytes();
            if (bytes.length > 5L * 1024L * 1024L) {
                throw new IllegalArgumentException("Uploaded resume exceeds the 5 MB limit.");
            }
            String extracted;
            if (fileName.endsWith(".pdf")) {
                if (!startsWith(bytes, new byte[]{0x25, 0x50, 0x44, 0x46, 0x2D})) { // %PDF-
                    throw new IllegalArgumentException("Invalid PDF file content.");
                }
                extracted = extractPdf(bytes);
            } else if (fileName.endsWith(".docx")) {
                if (!startsWith(bytes, new byte[]{0x50, 0x4B, 0x03, 0x04})) { // PK\x03\x04
                    throw new IllegalArgumentException("Invalid DOCX file content.");
                }
                extracted = extractDocx(bytes);
            } else if (fileName.endsWith(".txt") || fileName.endsWith(".md")) {
                if (containsNullByte(bytes)) {
                    throw new IllegalArgumentException("Invalid text resume content.");
                }
                extracted = new String(bytes, StandardCharsets.UTF_8);
            } else {
                throw new IllegalArgumentException("Unsupported resume format. Please upload .pdf, .docx, .txt, or .md.");
            }
            String cleaned = extracted == null ? "" : extracted.trim();
            if (cleaned.length() < 30) {
                throw new IllegalArgumentException("Could not extract sufficient readable text from the uploaded resume.");
            }
            return cleaned;
        } catch (IllegalArgumentException ex) {
            throw ex;
        } catch (IOException ex) {
            throw new IllegalArgumentException("Failed to read resume file.");
        }
    }

    private boolean startsWith(byte[] data, byte[] prefix) {
        if (data.length < prefix.length) return false;
        for (int i = 0; i < prefix.length; i++) {
            if (data[i] != prefix[i]) return false;
        }
        return true;
    }

    private boolean containsNullByte(byte[] data) {
        int limit = Math.min(data.length, 4096);
        for (int i = 0; i < limit; i++) {
            if (data[i] == 0) return true;
        }
        return false;
    }

    private String extractPdf(byte[] bytes) throws IOException {
        try (PDDocument document = Loader.loadPDF(bytes)) {
            PDFTextStripper stripper = new PDFTextStripper();
            return stripper.getText(document);
        }
    }

    private String extractDocx(byte[] bytes) throws IOException {
        try (XWPFDocument doc = new XWPFDocument(new ByteArrayInputStream(bytes));
             XWPFWordExtractor extractor = new XWPFWordExtractor(doc)) {
            return extractor.getText();
        }
    }
}

