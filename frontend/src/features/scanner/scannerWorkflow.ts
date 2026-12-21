import type { OpenExam, ScriptPage, SelectedFilters } from "./scannerTypes";

export const MAX_PAGE_BYTES = 15 * 1024 * 1024;

export const EMPTY_FILTERS: SelectedFilters = { branch: "", year: "", semester: "" };

export function matchesFilters(exam: OpenExam, filters: SelectedFilters): boolean {
  return (!filters.branch || exam.branch === filters.branch)
    && (!filters.year || exam.year === Number(filters.year))
    && (!filters.semester || exam.semester === Number(filters.semester));
}

export function insertPage(pages: ScriptPage[], page: ScriptPage, position: number): ScriptPage[] {
  if (!Number.isInteger(position) || position < 1 || position > pages.length + 1) {
    throw new Error(`Choose a page number from 1 to ${pages.length + 1}.`);
  }
  const updated = [...pages];
  updated.splice(position - 1, 0, page);
  return updated;
}

export function movePage(pages: ScriptPage[], index: number, destination: number): ScriptPage[] {
  if (index < 0 || index >= pages.length || destination < 0 || destination >= pages.length) return pages;
  const updated = [...pages];
  const [page] = updated.splice(index, 1);
  updated.splice(destination, 0, page);
  return updated;
}

export function pageFileError(file: File): string | null {
  const typeAllowed = ["image/jpeg", "image/png"].includes(file.type);
  const extensionAllowed = /\.(jpe?g|png)$/i.test(file.name);
  if (!typeAllowed && (file.type !== "" || !extensionAllowed)) return "Choose a JPEG or PNG image.";
  if (file.size === 0) return "The image is empty.";
  if (file.size > MAX_PAGE_BYTES) return "Each image must be 15 MB or smaller.";
  return null;
}

export function uploadForm(examId: string, pages: ScriptPage[]): FormData {
  const form = new FormData();
  const manifest = pages.map((page, index) => {
    // Part names identify files only within this request. Page order is explicit in the manifest.
    const filePart = `image-${(index + 1).toString(16).padStart(32, "0")}`;
    form.append(filePart, page.file);
    return { filePart, pageNumber: index + 1 };
  });
  form.append("manifest", new Blob([JSON.stringify({ examId, pages: manifest })], {
    type: "application/json",
  }), "manifest.json");
  return form;
}
