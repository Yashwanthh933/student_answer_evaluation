package com.answerscripts.student;

import java.util.List;

import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/students")
class StudentController {

    private final StudentService studentService;

    StudentController(StudentService studentService) {
        this.studentService = studentService;
    }

    @GetMapping
    StudentService.StudentListView students(
            @RequestParam(required = false) String search, Authentication authentication) {
        return studentService.listStudents(authentication.getName(), search);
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
}
