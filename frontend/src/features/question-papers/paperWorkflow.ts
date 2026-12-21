export const MAX_PAPER_BYTES = 15 * 1024 * 1024;

export function paperFileError(file: File | null): string | null {
  if (!file || file.size === 0) return "Choose a non-empty PDF file.";
  if (file.type !== "application/pdf" && !(file.type === "" && /\.pdf$/i.test(file.name))) return "Choose a PDF file.";
  if (file.size > MAX_PAPER_BYTES) return "The PDF must be 15 MB or smaller.";
  return null;
}

export function isAssignableExam(name: string): boolean {
  return name !== "Unassigned (before Module 5)";
}
