import { api } from "@/lib/api/client";
import type { ConfirmRequest, StudentCheck } from "@/lib/api/studentTypes";
import type {
  BranchExamOption, BranchSubmissions, BrowseResponse, ControllerScope, CorrectionResult, FilterOptions,
  StudentLinkDetails, SubmissionList, SubmissionPage,
} from "./submissionTypes";

const browser = "/api/submission-browser";

export async function getSubmissionFilters(): Promise<FilterOptions> {
  return (await api.get<FilterOptions>(`${browser}/filters`)).data;
}

export async function getSubmissions(query: string): Promise<SubmissionList> {
  return (await api.get<SubmissionList>(`${browser}/submissions${query ? `?${query}` : ""}`)).data;
}

export async function getBrowseGroups(): Promise<BrowseResponse> {
  return (await api.get<BrowseResponse>(`${browser}/browse`)).data;
}

export async function getSubmissionPages(id: string): Promise<SubmissionPage[]> {
  return (await api.get<SubmissionPage[]>(`${browser}/submissions/${encodeURIComponent(id)}/pages`)).data;
}

function studentLinkUrl(id: string): string {
  return `${browser}/submissions/${encodeURIComponent(id)}/student-link`;
}

export async function getStudentLink(id: string): Promise<StudentLinkDetails> {
  return (await api.get<StudentLinkDetails>(studentLinkUrl(id))).data;
}

export async function checkStudentLink(id: string, rollNumber: string): Promise<StudentCheck> {
  return (await api.post<StudentCheck>(`${studentLinkUrl(id)}/check`, { rollNumber })).data;
}

export async function correctStudentLink(id: string, request: ConfirmRequest): Promise<CorrectionResult> {
  return (await api.post<CorrectionResult>(`${studentLinkUrl(id)}/correct`, request)).data;
}

export async function getControllerScope(): Promise<ControllerScope> {
  return (await api.get<ControllerScope>("/api/exams/controller-scope")).data;
}

export async function getBranchExams(year: number): Promise<BranchExamOption[]> {
  return (await api.get<BranchExamOption[]>("/api/branch-submissions/exams", { params: { year } })).data;
}

export async function getBranchSubmissions(examId: string, page: number): Promise<BranchSubmissions> {
  return (await api.get<BranchSubmissions>(`/api/branch-submissions/exams/${encodeURIComponent(examId)}`, {
    params: { page },
  })).data;
}
