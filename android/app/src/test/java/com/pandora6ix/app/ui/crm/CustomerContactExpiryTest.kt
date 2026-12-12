package com.pandora6ix.app.ui.crm

import org.junit.Test
import org.junit.Assert.*
import java.time.LocalDate
import com.pandora6ix.app.ui.contracts.contractMediaType

class CustomerContactExpiryTest {
    @Test fun expiryUsesTheEndOfTheSelectedCompanyDayIncludingDst() {
        assertEquals("2030-01-02T16:00:00Z",contactExpiry(LocalDate.of(2030,1,2),"Asia/Shanghai"))
        assertEquals("2030-03-11T04:00:00Z",contactExpiry(LocalDate.of(2030,3,10),"America/New_York"))
    }
    @Test fun wordDownloadTypesPreserveWordInsteadOfRenamingToPdf() {
        assertEquals("application/msword",contractMediaType("合同.DOC"))
        assertEquals("application/vnd.openxmlformats-officedocument.wordprocessingml.document",contractMediaType("合同.docx"))
        assertEquals("application/pdf",contractMediaType("历史.pdf"))
    }
}
