import type { StudentImportResult, StudentSnapshot } from "./studentTypes";

export const MAX_STUDENT_CSV_BYTES = 15 * 1024 * 1024;

export function studentCsvError(file: File | null): string | null {
  if (!file || file.size === 0) return "Choose a non-empty CSV file.";
  if (!file.name.toLowerCase().endsWith(".csv")) return "Export the student list as a CSV file.";
  if (file.size > MAX_STUDENT_CSV_BYTES) return "The CSV must be 15 MB or smaller.";
  return null;
}

export function importCountText(result: StudentImportResult): string {
  return `Added ${result.addedCount} · Updated ${result.updatedCount} · Unchanged ${result.unchangedCount} · Rejected ${result.rejectedCount}`;
}

export function snapshotText(student: StudentSnapshot): string {
  return [student.rollNumber, student.name, student.branch,
    student.yearOfStudy == null ? null : `Year ${student.yearOfStudy}`, student.section ? `Section ${student.section}` : null, student.regulation]
    .filter((value) => value != null && value !== "").join(" · ");
}
