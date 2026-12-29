package com.careerpilot.resume;

import org.apache.pdfbox.Loader;
import org.apache.pdfbox.io.IOUtils;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.openxml4j.util.ZipSecureFile;
import org.apache.poi.xwpf.extractor.XWPFWordExtractor;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Locale;

/**
 * Memory-safe resume text extractor that validates file magic bytes before parsing and uses
 * temp-file-backed streaming (instead of buffering multi-MB byte[] arrays on heap) for PDF/DOCX.
 */
@Component
public class ResumeTextExtractor {

    private static final long MAX_BYTES = 5L * 1024L * 1024L;
    private static final byte[] PDF_MAGIC = {0x25, 0x50, 0x44, 0x46, 0x2D}; // %PDF-
    private static final byte[] ZIP_MAGIC = {0x50, 0x4B, 0x03, 0x04};       // PK\x03\x04

    static {
        // Tighten Apache POI zip-bomb protection for untrusted uploads on 512 MB instances.
        ZipSecureFile.setMinInflateRatio(0.01);
        ZipSecureFile.setMaxEntrySize(16L * 1024L * 1024L);
    }

    public String extractText(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("Uploaded file is empty.");
        }
        String original = file.getOriginalFilename() == null ? "" : file.getOriginalFilename().trim();
        if (original.contains("..") || original.contains("/") || original.contains("\\")) {
            throw new IllegalArgumentException("Invalid resume filename.");
        }
        if (file.getSize() > MAX_BYTES) {
            throw new IllegalArgumentException("Uploaded resume exceeds the 5 MB limit.");
        }

        String fileName = original.toLowerCase(Locale.ROOT);
        Path tempFile = null;
        try {
            if (fileName.endsWith(".pdf") || fileName.endsWith(".docx")) {
                tempFile = Files.createTempFile("cp-resume-", ".tmp");
                try (InputStream in = file.getInputStream()) {
                    long copied = Files.copy(in, tempFile, StandardCopyOption.REPLACE_EXISTING);
                    if (copied > MAX_BYTES) {
                        throw new IllegalArgumentException("Uploaded resume exceeds the 5 MB limit.");
                    }
                }
                String extracted;
                if (fileName.endsWith(".pdf")) {
                    if (!fileStartsWith(tempFile, PDF_MAGIC)) {
                        throw new IllegalArgumentException("Invalid PDF file content.");
                    }
                    extracted = extractPdf(tempFile);
                } else {
                    if (!fileStartsWith(tempFile, ZIP_MAGIC)) {
                        throw new IllegalArgumentException("Invalid DOCX file content.");
                    }
                    extracted = extractDocx(tempFile);
                }
                return validateExtracted(extracted);
            }

            if (fileName.endsWith(".txt") || fileName.endsWith(".md")) {
                byte[] bytes = file.getBytes();
                if (bytes.length > MAX_BYTES) {
                    throw new IllegalArgumentException("Uploaded resume exceeds the 5 MB limit.");
                }
                if (containsNullByte(bytes)) {
                    throw new IllegalArgumentException("Invalid text resume content.");
                }
                return validateExtracted(new String(bytes, StandardCharsets.UTF_8));
            }

            throw new IllegalArgumentException("Unsupported resume format. Please upload .pdf, .docx, .txt, or .md.");
        } catch (IllegalArgumentException ex) {
            throw ex;
        } catch (IOException ex) {
            throw new IllegalArgumentException("Failed to read resume file.");
        } finally {
            if (tempFile != null) {
                try {
                    Files.deleteIfExists(tempFile);
                } catch (IOException ignored) {
                    // Best-effort temp cleanup.
                }
            }
        }
    }

    private String validateExtracted(String extracted) {
        String cleaned = extracted == null ? "" : extracted.trim();
        if (cleaned.length() < 30) {
            throw new IllegalArgumentException("Could not extract sufficient readable text from the uploaded resume.");
        }
        return cleaned;
    }

    private boolean fileStartsWith(Path path, byte[] prefix) throws IOException {
        byte[] header = new byte[prefix.length];
        try (InputStream in = Files.newInputStream(path)) {
            int read = in.readNBytes(header, 0, prefix.length);
            if (read < prefix.length) {
                return false;
            }
            for (int i = 0; i < prefix.length; i++) {
                if (header[i] != prefix[i]) {
                    return false;
                }
            }
            return true;
        }
    }

    private boolean containsNullByte(byte[] data) {
        int limit = Math.min(data.length, 4096);
        for (int i = 0; i < limit; i++) {
            if (data[i] == 0) {
                return true;
            }
        }
        return false;
    }

    private String extractPdf(Path tempFile) throws IOException {
        try (PDDocument document = Loader.loadPDF(tempFile.toFile(), IOUtils.createTempFileOnlyStreamCache())) {
            document.setResourceCache(null);
            PDFTextStripper stripper = new PDFTextStripper();
            stripper.setSortByPosition(false);
            return stripper.getText(document);
        }
    }

    private String extractDocx(Path tempFile) throws IOException {
        try (InputStream in = Files.newInputStream(tempFile);
             XWPFDocument doc = new XWPFDocument(in);
             XWPFWordExtractor extractor = new XWPFWordExtractor(doc)) {
            return extractor.getText();
        }
    }
}
