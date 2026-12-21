import type { JobStatus, JobType, ProcessingFilters } from "./processingTypes";

export const JOB_STATUSES: JobStatus[] = ["QUEUED", "RUNNING", "SUCCEEDED", "FAILED"];
export const JOB_TYPES: JobType[] = ["READ", "MARK"];

export function processingFilters(params: URLSearchParams): ProcessingFilters {
  const status = params.get("status") ?? "";
  const type = params.get("type") ?? "";
  const page = Number(params.get("page") ?? 0);
  return {
    status: JOB_STATUSES.find((value) => value === status) ?? "",
    type: JOB_TYPES.find((value) => value === type) ?? "",
    examId: params.get("examId") ?? "",
    page: Number.isSafeInteger(page) && page >= 0 ? page : 0,
  };
}

export function processingQuery(filters: ProcessingFilters): string {
  const params = new URLSearchParams();
  if (filters.status) params.set("status", filters.status);
  if (filters.type) params.set("type", filters.type);
  if (filters.examId) params.set("examId", filters.examId);
  if (filters.page) params.set("page", String(filters.page));
  return params.toString();
}

export function jobIsFinished(status: JobStatus): boolean {
  return status === "SUCCEEDED" || status === "FAILED";
}

export function jobCanRetry(status: JobStatus, retried: boolean, canRetry: boolean): boolean {
  return canRetry && status === "FAILED" && !retried;
}
