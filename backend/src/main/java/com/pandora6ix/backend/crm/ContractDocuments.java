package com.pandora6ix.backend.crm;

import com.pandora6ix.backend.api.BusinessException;
import org.apache.poi.hwpf.extractor.WordExtractor;
import org.apache.poi.xwpf.extractor.XWPFWordExtractor;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Locale;

final class ContractDocuments {
    private ContractDocuments() {}
    private static final int MAX_BYTES = 10 * 1024 * 1024;
    private static final byte[] PDF = "%PDF-".getBytes(StandardCharsets.US_ASCII);
    private static final byte[] OLE = {(byte) 0xd0, (byte) 0xcf, 0x11, (byte) 0xe0, (byte) 0xa1, (byte) 0xb1, 0x1a, (byte) 0xe1};

    static byte[] read(MultipartFile file) {
        if (file.isEmpty() || file.getSize() > MAX_BYTES) throw BusinessException.invalid("请选择 10 MiB 以内的 PDF 或 Word 合同。");
        try (var input = file.getInputStream()) {
            byte[] bytes = input.readNBytes(MAX_BYTES + 1);
            if (bytes.length > MAX_BYTES) throw BusinessException.invalid("合同文件不能超过 10 MiB。");
            return bytes;
        } catch (IOException ex) {
            throw BusinessException.invalid("无法读取合同文件，请重新选择。");
        }
    }

    static boolean isPdf(byte[] bytes) {
        return bytes.length >= PDF.length && Arrays.equals(Arrays.copyOf(bytes, PDF.length), PDF);
    }

    static void validate(byte[] bytes, String name) {
        String lower = name == null ? "" : name.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".pdf") && isPdf(bytes)) return;
        if (lower.endsWith(".doc") || lower.endsWith(".docx")) {
            wordText(bytes);
            return;
        }
        throw BusinessException.invalid("请选择有效的 PDF、DOC 或 DOCX 合同。");
    }

    static String wordText(byte[] bytes) {
        try {
            String text;
            if (bytes.length >= OLE.length && Arrays.equals(Arrays.copyOf(bytes, OLE.length), OLE)) {
                try (var extractor = new WordExtractor(new ByteArrayInputStream(bytes))) {
                    text = extractor.getText();
                }
            } else if (bytes.length >= 4 && bytes[0] == 'P' && bytes[1] == 'K') {
                try (var document = new XWPFDocument(new ByteArrayInputStream(bytes));
                     var extractor = new XWPFWordExtractor(document)) {
                    text = extractor.getText();
                }
            } else throw BusinessException.invalid("文件内容不是有效的 Word 文档。");
            if (text.length() > 120_000) throw BusinessException.invalid("合同正文过长，请拆分后导入。");
            return text.replace('\u0007', '\t').replace("\r", "\n").trim();
        } catch (IOException | RuntimeException ex) {
            if (ex instanceof BusinessException business) throw business;
            throw BusinessException.invalid("Word 文件损坏、已加密或格式不支持，请检查后重新导入。");
        }
    }

    static String mediaType(byte[] bytes) {
        if (isPdf(bytes)) return "application/pdf";
        return bytes.length >= 4 && bytes[0] == 'P' && bytes[1] == 'K'
                ? "application/vnd.openxmlformats-officedocument.wordprocessingml.document" : "application/msword";
    }
}
