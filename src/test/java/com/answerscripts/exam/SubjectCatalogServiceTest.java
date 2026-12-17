package com.answerscripts.exam;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;

import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

class SubjectCatalogServiceTest {

    private final SubjectCatalogService service = new SubjectCatalogService(
            new ObjectMapper(), Path.of("config/subject-catalog.json").toString());

    @Test
    void r23OnlyOffersTheCseMappingsAndR25CatalogRemainsAvailable() {
        var r23 = service.options(Regulation.R23, null, null, null);
        var r25 = service.options(Regulation.R25, null, null, null);

        assertEquals(55, r23.size());
        assertTrue(r23.stream().allMatch(item -> item.regulation() == Regulation.R23 && item.branch().equals("CSE")));
        assertEquals(459, r25.size());
        assertTrue(r25.stream().allMatch(item -> item.regulation() == Regulation.R25));
        assertEquals(459, service.options(null, null, null, null).size());
    }

    @Test
    void exactSelectionsUseRegulationBranchYearAndSemesterTogether() {
        var matches = service.options(Regulation.R23, "CSE", 2, 2);
        assertTrue(matches.stream().allMatch(item -> item.regulation() == Regulation.R23
                && item.branch().equals("CSE") && item.year() == 2 && item.semester() == 2));
        assertTrue(matches.stream().anyMatch(item -> item.courseCode().equals("23CSE106")
                && item.subjectName().equals("Database Management Systems")));

        assertTrue(service.options(Regulation.R23, "Data Science", 2, 2).isEmpty());
        assertTrue(service.options(Regulation.R25, "CSE", 2, 2).stream()
                .allMatch(item -> item.regulation() == Regulation.R25));
    }

    @Test
    void aSubjectMappingCannotBeUsedUnderAnotherRegulation() {
        var r23 = service.options(Regulation.R23, "CSE", 2, 2).getFirst();

        assertEquals(r23, service.require(r23.id(), Regulation.R23, "CSE", 2, 2));
        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> service.require(r23.id(), Regulation.R25, "CSE", 2, 2));
        assertEquals(HttpStatus.BAD_REQUEST, error.getStatusCode());
    }
}
