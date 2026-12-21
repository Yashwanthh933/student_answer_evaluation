package com.answerscripts.student;

import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.http.HttpStatus;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/students")
class StudentController {

    private final StudentService studentService;
    private final StudentRosterService rosterService;

    StudentController(StudentService studentService, StudentRosterService rosterService) {
        this.studentService = studentService;
        this.rosterService = rosterService;
    }

    @GetMapping
    StudentService.StudentListView students(
            @RequestParam(required = false) String search, Authentication authentication) {
        return studentService.listStudents(authentication.getName(), search);
    }

    @GetMapping("/groups")
    StudentRosterService.RosterDirectory groups(Authentication authentication) {
        return rosterService.groups(authentication.getName());
    }

    @GetMapping("/roster")
    StudentRosterService.RosterPage roster(Authentication authentication,
            @RequestParam(required = false) String branch, @RequestParam(required = false) Integer year,
            @RequestParam(required = false) String regulation, @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page) {
        return rosterService.page(authentication.getName(), branch, year, regulation, search, page);
    }

    @PutMapping("/{id}")
    StudentService.StudentView update(Authentication authentication, @PathVariable UUID id,
            @Valid @RequestBody UpdateRequest request) {
        return rosterService.update(authentication.getName(), id, new StudentRosterService.StudentUpdate(
                request.rollNumber(), request.name(), request.branch(), request.yearOfStudy(), request.section(),
                request.regulation(), request.updatedAt()));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(Authentication authentication, @PathVariable UUID id, @RequestParam String updatedAt) {
        rosterService.delete(authentication.getName(), id, updatedAt);
    }

    @GetMapping("/imports")
    List<StudentService.StudentImportView> imports(Authentication authentication) {
        return studentService.listImports(authentication.getName());
    }

    @PostMapping(path = "/imports", consumes = "multipart/form-data")
    StudentService.StudentImportView importStudents(
            Authentication authentication, @RequestParam("file") MultipartFile file) {
        return studentService.importCsv(authentication.getName(), file);
    }

    record UpdateRequest(@NotBlank @Size(max = 120) String rollNumber, @Size(max = 200) String name,
                         @NotBlank @Size(max = 80) String branch, @Min(1) @Max(4) Integer yearOfStudy,
                         @Size(max = 80) String section, @Size(max = 3) String regulation,
                         @NotBlank String updatedAt) {}
}
