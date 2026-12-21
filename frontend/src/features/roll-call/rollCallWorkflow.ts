import type { RollCall } from "./rollCallTypes";

export function rollCallPage(value: string | null): number {
  if (!value || !/^\d+$/.test(value)) return 0;
  const page = Number(value);
  return Number.isSafeInteger(page) && page <= 2147483647 ? page : 0;
}

export function rollCallPageCount(result: RollCall): number {
  const pages = [result.missingStudents, result.duplicates, result.unlinkedSubmissions, result.outsideStudents];
  return Math.max(1, ...pages.map((page) => Math.ceil(page.totalCount / page.pageSize)));
}

export function submissionLink(examId: string, submissionId: string): string {
  const params = new URLSearchParams({ examId, submission: submissionId });
  return `/workspace/submissions?${params}`;
}
