import assert from "node:assert/strict";
import test from "node:test";
import {
  examDefaults, examRequest, examTypeLabel, matchingOfferings,
} from "../src/features/exams/examWorkflow.ts";
import {
  isAssignableExam, MAX_PAPER_BYTES, paperFileError,
} from "../src/features/question-papers/paperWorkflow.ts";

test("exam defaults retain the selected catalog fields and branch scope", () => {
  assert.equal(examDefaults(undefined, "CSE").branch, "CSE");
  assert.equal(examDefaults().regulation, "R25");
  assert.match(examDefaults().academicYear, /^\d{4}-\d{4}$/);
  const exam = {
    examType: "MID_TERM_2", regulation: "R23", branch: "CSE", year: 3,
    semester: 1, subjectMappingId: "subject-1", examDate: "2026-12-19", status: "CLOSED",
  };
  const values = examDefaults(exam);
  assert.equal(values.year, "3");
  assert.deepEqual(examRequest(values), {
    examType: "MID_TERM_2", regulation: "R23", branch: "CSE", year: 3, semester: 1,
    subjectMappingId: "subject-1", examDate: "2026-12-19", status: "CLOSED",
    academicYear: values.academicYear,
  });
});

test("legacy updates retain the historical exam fields", () => {
  const exam = {
    examType: "LEGACY", regulation: "R25", branch: "CSE", year: 2,
    semester: null, subjectMappingId: null, examDate: "2026-12-19", status: "OPEN",
  };
  const values = { ...examDefaults(exam), branch: "EEE", examDate: "2026-12-20" };
  assert.deepEqual(examRequest(values, exam), {
    examType: "LEGACY", regulation: "R25", branch: "CSE", year: 2, semester: null,
    subjectMappingId: null, examDate: "2026-12-20", status: "OPEN", academicYear: null,
  });
  assert.throws(() => examRequest({ ...values, examType: "" }), /examination type/);
  assert.equal(examTypeLabel("LEGACY", "Old exam"), "Old exam");
  assert.equal(examTypeLabel("END_SEMESTER"), "End Semester");
});

test("catalog filtering combines the chosen branch, year and semester", () => {
  const offerings = [
    { id: "a", branch: "CSE", year: 2, semester: 1 },
    { id: "b", branch: "CSE", year: 2, semester: 2 },
    { id: "c", branch: "EEE", year: 2, semester: 1 },
  ];
  assert.deepEqual(matchingOfferings(offerings, "CSE", "2", "1").map((item) => item.id), ["a"]);
  assert.equal(matchingOfferings(offerings, "", "2", "").length, 3);
});

test("question paper selection checks PDF type, size and the placeholder exam", () => {
  assert.match(paperFileError(null), /non-empty PDF/);
  assert.match(paperFileError(new File([], "paper.pdf", { type: "application/pdf" })), /non-empty PDF/);
  assert.match(paperFileError(new File(["image"], "paper.png", { type: "image/png" })), /PDF file/);
  assert.equal(paperFileError(new File(["pdf"], "paper.pdf", { type: "application/pdf" })), null);
  assert.equal(paperFileError(new File(["pdf"], "paper.PDF")), null);
  assert.match(paperFileError({ name: "paper.pdf", type: "application/pdf", size: MAX_PAPER_BYTES + 1 }), /15 MB/);
  assert.equal(isAssignableExam("Unassigned (before Module 5)"), false);
  assert.equal(isAssignableExam("Mid Term 1"), true);
});
