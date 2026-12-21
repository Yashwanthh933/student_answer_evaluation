import assert from "node:assert/strict";
import test from "node:test";
import {
  displayStatus, EMPTY_SUBMISSION_FILTERS, groupBrowse, identityLabel, processingLabel,
  readSubmissionFilters, readSubmissionPage, submissionQuery, sumBrowseCounts,
} from "../src/features/submissions/submissionWorkflow.ts";

test("filters round-trip through a URL and discard unknown identity values", () => {
  const filters = { ...EMPTY_SUBMISSION_FILTERS, branch: "CSE (AI)", year: "4", rollNumberPrefix: "  ABC  ", identityStatus: "FLAGGED" };
  const query = submissionQuery(filters);
  const parsed = readSubmissionFilters(new URLSearchParams(query));
  assert.equal(parsed.branch, "CSE (AI)");
  assert.equal(parsed.rollNumberPrefix, "ABC");
  assert.equal(parsed.identityStatus, "FLAGGED");
  assert.equal(readSubmissionFilters(new URLSearchParams("identityStatus=OTHER")).identityStatus, "");
  assert.equal(submissionQuery(EMPTY_SUBMISSION_FILTERS), "");
  assert.equal(readSubmissionPage("12"), 12);
  for (const value of [null, "", "-1", "1.5", "999999999999"]) assert.equal(readSubmissionPage(value), 0);
});

test("identity and processing labels distinguish flags and job types", () => {
  assert.equal(identityLabel({ status: "SCANNED", branchYearMismatch: false, duplicateForExam: false }), "Needs student");
  assert.equal(identityLabel({ status: "IDENTIFIED", branchYearMismatch: true, duplicateForExam: true }), "Flagged · branch/year mismatch, duplicate");
  assert.equal(identityLabel({ status: "IDENTIFIED", branchYearMismatch: false, duplicateForExam: false }), "Identified");
  assert.equal(processingLabel("RUNNING", "MARK"), "Marking");
  assert.equal(processingLabel("QUEUED", "READ"), "Reading queued");
  assert.equal(displayStatus("WAITING_FOR_RUBRIC"), "Waiting for rubric");
  assert.equal(processingLabel(null), "—");
});

test("browse groups retain unspecified semesters and sum counts", () => {
  const base = { branch: "CSE", year: 4, semester: 1, examId: "a", examName: "Mid Term 1", subjectName: "DL",
    submissionCount: 3, identifiedCount: 2, needsStudentCount: 1 };
  const groups = [base, { ...base, examId: "b", semester: null }, { ...base, branch: "ECE", examId: "c" }];
  const branches = groupBrowse(groups);
  assert.equal(branches.length, 2);
  assert.equal(branches[0].years[0].semesters.length, 2);
  assert.equal(branches[0].years[0].semesters[1].semester, null);
  assert.deepEqual(sumBrowseCounts(groups), { submissionCount: 9, identifiedCount: 6, needsStudentCount: 3 });
  assert.deepEqual(groupBrowse([]), []);
});
