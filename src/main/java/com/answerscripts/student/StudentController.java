package com.answerscripts.student;

import java.security.Principal;
import java.util.List;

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
    StudentService.StudentListView students(@RequestParam(required = false) String search) {
        return studentService.listStudents(search);
    }

    @GetMapping("/imports")
    List<StudentService.StudentImportView> imports() {
        return studentService.listImports();
    }

    @PostMapping(path = "/imports", consumes = "multipart/form-data")
    StudentService.StudentImportView importStudents(Principal principal, @RequestParam("file") MultipartFile file) {
        return studentService.importCsv(principal.getName(), file);
    }
}
