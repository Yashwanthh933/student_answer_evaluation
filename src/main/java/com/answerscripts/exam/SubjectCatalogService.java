package com.answerscripts.exam;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import tools.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class SubjectCatalogService {

    private final ObjectMapper objectMapper;
    private final Path catalogFile;

    public SubjectCatalogService(
            ObjectMapper objectMapper,
            @Value("${app.exam.subject-catalog-file:./config/subject-catalog.json}") String catalogFile) {
        this.objectMapper = objectMapper;
        this.catalogFile = Path.of(catalogFile);
    }

    public List<SubjectOffering> options(Regulation regulation, String branch, Integer year, Integer semester) {
        Regulation selectedRegulation = regulation == null ? Regulation.R25 : regulation;
        List<SubjectOffering> offerings = loadOfferings();
        if (branch == null || branch.isBlank() || year == null || semester == null) {
            return offerings.stream().filter(offering -> offering.regulation() == selectedRegulation).toList();
        }
        return offerings.stream()
                .filter(offering -> offering.regulation() == selectedRegulation
                        && offering.branch().equals(branch)
                        && offering.year() == year && offering.semester() == semester)
                .toList();
    }

    public SubjectOffering require(String mappingId, Regulation regulation, String branch, Integer year, Integer semester) {
        if (branch == null || year == null || semester == null) {
            throw badRequest("Choose a branch, year, and semester.");
        }
        if (mappingId == null || mappingId.isBlank()) {
            throw badRequest("Choose a subject from the curriculum catalog.");
        }
        return loadOfferings().stream()
                .filter(offering -> offering.id().equals(mappingId))
                .findFirst()
                .filter(offering -> offering.regulation() == regulation
                        && offering.branch().equals(branch)
                        && offering.year() == year && offering.semester() == semester)
                .orElseThrow(() -> badRequest("The selected subject mapping does not match the regulation, branch, year, and semester."));
    }

    private List<SubjectOffering> loadOfferings() {
        try (var input = Files.newInputStream(catalogFile)) {
            Catalog catalog = objectMapper.readValue(input, Catalog.class);
            if (catalog == null) {
                throw new IllegalArgumentException("The subject catalog is required.");
            }
            List<SubjectOffering> offerings = catalog.offerings() == null ? List.of() : catalog.offerings();
            Set<String> ids = new HashSet<>();
            Set<String> combinations = new HashSet<>();
            List<SubjectOffering> clean = new ArrayList<>();
            for (SubjectOffering offering : offerings) {
                if (offering == null || blank(offering.id()) || offering.id().length() > 120
                        || offering.regulation() == null
                        || blank(offering.branch()) || offering.branch().length() > 80
                        || blank(offering.subjectName()) || offering.subjectName().length() > 200
                        || blank(offering.courseCode()) || offering.courseCode().length() > 80
                        || offering.year() < 1 || offering.year() > 4
                        || offering.semester() < 1 || offering.semester() > 2) {
                    throw new IllegalArgumentException("Every subject mapping needs an ID, branch, year, semester, subject, and course code.");
                }
                String combination = offering.regulation() + "\u0000" + offering.branch() + "\u0000" + offering.year() + "\u0000"
                        + offering.semester() + "\u0000" + offering.subjectName();
                if (!ids.add(offering.id()) || !combinations.add(combination)) {
                    throw new IllegalArgumentException("Subject mapping IDs and branch/year/semester/subject combinations must be unique.");
                }
                clean.add(offering);
            }
            return clean.stream()
                    .sorted(java.util.Comparator.comparing(SubjectOffering::regulation)
                            .thenComparing(SubjectOffering::branch)
                            .thenComparingInt(SubjectOffering::year)
                            .thenComparingInt(SubjectOffering::semester)
                            .thenComparing(SubjectOffering::subjectName))
                    .toList();
        } catch (IOException | IllegalArgumentException exception) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR,
                    "Could not read the subject catalog. Check " + catalogFile + ".", exception);
        }
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }

    private static ResponseStatusException badRequest(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }

    public record Catalog(List<SubjectOffering> offerings) {}

    public record SubjectOffering(
            String id, Regulation regulation, String branch, int year, int semester,
            String subjectName, String courseCode) {}
}
