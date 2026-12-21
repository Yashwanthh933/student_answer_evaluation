import type { ConfirmRequest, StudentCheck } from "@/lib/api/studentTypes";
import { api } from "@/lib/api/client";
import type {
  ConfirmationPage, ConfirmationResult, ExamFilters, OpenExam, UploadReceipt,
} from "./scannerTypes";
import { uploadForm } from "./scannerWorkflow";
import type { ScriptPage } from "./scannerTypes";

export async function getScannerExams() {
  const [exams, filters] = await Promise.all([
    api.get<OpenExam[]>("/api/submissions/open-exams"),
    api.get<ExamFilters>("/api/submissions/exam-filters"),
  ]);
  return { exams: exams.data, filters: filters.data };
}

export async function uploadPages(examId: string, pages: ScriptPage[]): Promise<UploadReceipt> {
  const { data } = await api.post<UploadReceipt>("/api/submissions", uploadForm(examId, pages));
  if (!data.submissionId || !Number.isInteger(data.pageCount)) {
    throw new Error("No submission receipt was returned. Check My submissions before trying again.");
  }
  return data;
}

function confirmationUrl(submissionId: string): string {
  return `/api/submissions/${encodeURIComponent(submissionId)}/student-confirmation`;
}

export async function getConfirmation(submissionId: string): Promise<ConfirmationPage> {
  return (await api.get<ConfirmationPage>(confirmationUrl(submissionId))).data;
}

export async function checkStudent(submissionId: string, rollNumber: string): Promise<StudentCheck> {
  return (await api.post<StudentCheck>(`${confirmationUrl(submissionId)}/check`, { rollNumber })).data;
}

export async function confirmStudent(submissionId: string, request: ConfirmRequest): Promise<ConfirmationResult> {
  return (await api.post<ConfirmationResult>(`${confirmationUrl(submissionId)}/confirm`, request)).data;
}
