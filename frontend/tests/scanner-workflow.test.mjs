import assert from "node:assert/strict";
import test from "node:test";
import {
  EMPTY_FILTERS, MAX_PAGE_BYTES, insertPage, matchesFilters, movePage, pageFileError, uploadForm,
} from "../src/features/scanner/scannerWorkflow.ts";

const exam = {
  id: "exam-1", name: "Mid Term 2", examType: "MID_TERM_2", regulation: "R25",
  subjectName: "Deep Learning", courseCode: "DL1", branch: "CSE", year: 4, semester: 1,
  examDate: null, questionPaperName: "dl.pdf",
};

function page(id) {
  return { id, file: new File([`image ${id}`], `page-${id}.png`, { type: "image/png" }), previewUrl: "" };
}

test("exam filters combine branch, year and semester", () => {
  assert.equal(matchesFilters(exam, EMPTY_FILTERS), true);
  assert.equal(matchesFilters(exam, { branch: "CSE", year: "4", semester: "1" }), true);
  assert.equal(matchesFilters(exam, { branch: "ECE", year: "4", semester: "" }), false);
  assert.equal(matchesFilters(exam, { branch: "", year: "3", semester: "" }), false);
  assert.equal(matchesFilters({ ...exam, semester: null }, { branch: "", year: "", semester: "1" }), false);
});

test("inserting and moving pages preserves the explicit order", () => {
  const original = [page(1), page(3)];
  const inserted = insertPage(original, page(2), 2);
  assert.deepEqual(inserted.map((item) => item.id), [1, 2, 3]);
  assert.deepEqual(original.map((item) => item.id), [1, 3]);
  assert.deepEqual(movePage(inserted, 2, 0).map((item) => item.id), [3, 1, 2]);
  assert.deepEqual(movePage(inserted, 0, 8), inserted);
  assert.throws(() => insertPage(original, page(4), 0));
  assert.throws(() => insertPage(original, page(4), 4));
  assert.throws(() => insertPage(original, page(4), 1.5));
});

test("page selection checks type, size and empty files", () => {
  assert.equal(pageFileError({ type: "image/jpeg", name: "a.jpg", size: 1 }), null);
  assert.equal(pageFileError({ type: "", name: "a.PNG", size: MAX_PAGE_BYTES }), null);
  assert.match(pageFileError({ type: "application/pdf", name: "a.pdf", size: 1 }), /JPEG or PNG/);
  assert.match(pageFileError({ type: "image/png", name: "a.png", size: 0 }), /empty/);
  assert.match(pageFileError({ type: "image/png", name: "a.png", size: MAX_PAGE_BYTES + 1 }), /15 MB/);
});

test("upload manifest identifies each image and its position", async () => {
  const form = uploadForm("exam-1", [page(3), page(1)]);
  const manifest = JSON.parse(await form.get("manifest").text());
  assert.equal(manifest.examId, "exam-1");
  assert.deepEqual(manifest.pages.map((item) => item.pageNumber), [1, 2]);
  assert.notEqual(manifest.pages[0].filePart, manifest.pages[1].filePart);
  assert.match(manifest.pages[0].filePart, /^image-[0-9a-f]{32}$/);
  assert.equal(form.get(manifest.pages[0].filePart).name, "page-3.png");
  assert.equal(form.get(manifest.pages[1].filePart).name, "page-1.png");
});
