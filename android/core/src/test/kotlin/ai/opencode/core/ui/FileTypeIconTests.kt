package ai.opencode.core.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class FileTypeIconTests {
    @Test
    fun officeDocumentsGetDistinctIconsEvenWithAGenericMimeType() {
        assertEquals("pdf", fileTypeIconName("report.PDF", "application/octet-stream"))
        assertEquals("word", fileTypeIconName("report.docx", "application/zip"))
        assertEquals("local-spreadsheet", fileTypeIconName("report.xlsx", "application/octet-stream"))
        assertEquals("local-spreadsheet", fileTypeIconName("data.csv"))
        assertEquals("powerpoint", fileTypeIconName("slides.pptx"))
    }

    @Test
    fun mimeTypeIdentifiesAnAttachmentWithoutARecognizedExtension() {
        assertEquals("pdf", fileTypeIconName("download", "application/pdf"))
        assertEquals("local-spreadsheet", fileTypeIconName("download", "text/csv; charset=utf-8"))
        assertEquals("video", fileTypeIconName("download", "video/mp4"))
        assertEquals("zip", fileTypeIconName("download", "application/zip"))
        assertEquals("document", fileTypeIconName("download"))
    }
}
