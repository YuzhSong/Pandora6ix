package com.pandora6ix.backend.crm;

import com.pandora6ix.backend.api.BusinessException;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;

import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import static org.junit.jupiter.api.Assertions.*;

class ContractDocumentsTests {
    @Test void readsDocxAndRecognizesItsContentWithDocExtension() throws Exception {
        byte[] bytes;
        try (var document = new XWPFDocument(); var out = new ByteArrayOutputStream()) {
            document.createParagraph().createRun().setText("乙方承担的劳务内容、要求为：整理客户资料。");
            document.write(out);
            bytes = out.toByteArray();
        }
        assertTrue(ContractDocuments.wordText(bytes).contains("整理客户资料"));
        ContractDocuments.validate(bytes, "contract.doc");
        ContractDocuments.validate(bytes, "contract.docx");
        assertEquals("application/vnd.openxmlformats-officedocument.wordprocessingml.document", ContractDocuments.mediaType(bytes));
        assertThrows(BusinessException.class, () -> ContractDocuments.validate(bytes, "fake.pdf"));
        assertThrows(BusinessException.class, () -> ContractDocuments.wordText(new byte[]{'P', 'K', 3, 4}));
    }

    @Test
    @EnabledIfSystemProperty(named = "contract.samples", matches = ".+")
    void readsProvidedWordSamples() throws Exception {
        Path directory = Path.of(System.getProperty("contract.samples"));
        for (String name : new String[]{"劳务合同.doc", "劳务合同2.doc"}) {
            byte[] bytes = Files.readAllBytes(directory.resolve(name));
            ContractDocuments.validate(bytes, name);
            String text = ContractDocuments.wordText(bytes);
            assertTrue(text.contains("乙方"), name);
            assertTrue(text.contains("劳务"), name);
            assertTrue(text.contains("报酬"), name);
        }
    }
}
