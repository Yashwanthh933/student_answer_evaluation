package com.answerscripts.exam;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class ExamFinalMarksExportServiceTest {

    @Test
    void neutralizesSpreadsheetFormulaPrefixesAndKeepsOrdinaryText() {
        assertEquals("'=SUM(A1:A2)", ExamFinalMarksExportService.safeSpreadsheetCell("=SUM(A1:A2)"));
        assertEquals("' +cmd", ExamFinalMarksExportService.safeSpreadsheetCell(" +cmd"));
        assertEquals("'\t=1+1", ExamFinalMarksExportService.safeSpreadsheetCell("\t=1+1"));
        assertEquals("'@value", ExamFinalMarksExportService.safeSpreadsheetCell("@value"));
        assertEquals("A123", ExamFinalMarksExportService.safeSpreadsheetCell("A123"));
    }
}
