package com.answerscripts.exam;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.Set;
import java.util.stream.Collectors;

import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

class SubjectCatalogServiceTest {

    private final SubjectCatalogService service = new SubjectCatalogService(
            new ObjectMapper(), Path.of("config/subject-catalog.json").toString());

    @Test
    void r23CoversAllMitsProgrammesAndR25CatalogRemainsAvailable() {
        var r23 = service.options(Regulation.R23, null, null, null);
        var r25 = service.options(Regulation.R25, null, null, null);

        assertEquals(605, r23.size());
        assertEquals(Set.of("CSE", "Data Science", "AIML", "CS-AI", "Cyber Security", "EEE",
                        "ECE", "Mechanical", "Civil", "CST", "Networks"),
                r23.stream().map(SubjectCatalogService.SubjectOffering::branch).collect(Collectors.toSet()));
        assertTrue(r23.stream().allMatch(item -> item.regulation() == Regulation.R23));
        for (String branch : r23.stream().map(SubjectCatalogService.SubjectOffering::branch).distinct().toList()) {
            for (int year = 1; year <= 4; year++) {
                for (int semester = 1; semester <= 2; semester++) {
                    int selectedYear = year;
                    int selectedSemester = semester;
                    assertTrue(r23.stream().anyMatch(item -> item.branch().equals(branch)
                                    && item.year() == selectedYear && item.semester() == selectedSemester),
                            branch + " year " + year + " semester " + semester);
                }
            }
        }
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

        assertTrue(service.options(Regulation.R23, "Data Science", 2, 1).stream()
                .anyMatch(item -> item.courseCode().equals("23CSD101") && item.subjectName().equals("Database Systems")));
        assertTrue(service.options(Regulation.R23, "Civil", 2, 1).stream()
                .anyMatch(item -> item.courseCode().equals("23CE103") && item.subjectName().equals("Surveying")));
        assertTrue(service.options(Regulation.R23, "ECE", 3, 1).stream()
                .anyMatch(item -> item.courseCode().equals("23ECE110") && item.subjectName().equals("Digital Communication")));
        assertTrue(service.options(Regulation.R25, "CSE", 2, 2).stream()
                .allMatch(item -> item.regulation() == Regulation.R25));
    }

    @Test
    void branchAndYearFiltersStillApplyWhenOtherFiltersAreUnselected() {
        var cse = service.options(Regulation.R23, "CSE", null, null);
        var cseYearTwo = service.options(Regulation.R23, "CSE", 2, null);

        assertTrue(!cse.isEmpty());
        assertTrue(cse.stream().allMatch(item -> item.branch().equals("CSE")));
        assertTrue(!cseYearTwo.isEmpty());
        assertTrue(cseYearTwo.stream().allMatch(item -> item.branch().equals("CSE") && item.year() == 2));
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
