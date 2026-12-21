import assert from "node:assert/strict";
import test from "node:test";
import {
  importCountText, MAX_STUDENT_CSV_BYTES, snapshotText, studentCsvError,
} from "../src/features/students/studentWorkflow.ts";

test("student CSV validation accepts exported CSVs and checks the size limit", () => {
  assert.equal(studentCsvError(new File(["roll_number,branch\nA,CSE"], "students.CSV")), null);
  assert.match(studentCsvError(null), /non-empty/);
  assert.match(studentCsvError(new File([], "students.csv")), /non-empty/);
  assert.match(studentCsvError(new File(["data"], "students.xlsx")), /CSV/);
  assert.match(studentCsvError({ name: "students.csv", size: MAX_STUDENT_CSV_BYTES + 1 }), /15 MB/);
});

test("import summaries show counts and optional student details", () => {
  assert.equal(importCountText({ addedCount: 2, updatedCount: 1, unchangedCount: 3, rejectedCount: 1 }),
    "Added 2 · Updated 1 · Unchanged 3 · Rejected 1");
  assert.equal(snapshotText({ rollNumber: "TEST001", name: null, branch: "CSE", yearOfStudy: 4, section: "A" }),
    "TEST001 · CSE · Year 4 · Section A");
});
