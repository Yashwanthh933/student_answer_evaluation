import { api } from "@/lib/api/client";
import type {
  AssignmentOverview, ControllerScope, Exam, ExamReference, ExamRequest, ExportSummary,
  MarkingStructure, Regulation, ReviewAssignment, SubjectOffering,
} from "./examTypes";

export async function getExamScope(): Promise<ControllerScope> {
  return (await api.get<ControllerScope>("/api/exams/controller-scope")).data;
}
export async function getExamReference(): Promise<ExamReference> {
  return (await api.get<ExamReference>("/api/exams/reference-data")).data;
}
export async function getExams(): Promise<Exam[]> {
  return (await api.get<Exam[]>("/api/exams")).data;
}
export async function getOfferings(regulation: Regulation): Promise<SubjectOffering[]> {
  return (await api.get<SubjectOffering[]>("/api/exams/subject-offerings", { params: { regulation } })).data;
}
export async function saveExam(request: ExamRequest, id?: string): Promise<Exam> {
  return id
    ? (await api.put<Exam>(`/api/exams/${encodeURIComponent(id)}`, request)).data
    : (await api.post<Exam>("/api/exams", request)).data;
}
export async function saveChoiceRules(id: string, rulesText: string): Promise<MarkingStructure> {
  return (await api.put<MarkingStructure>(`/api/exams/${encodeURIComponent(id)}/choice-rules`, { rulesText })).data;
}
export async function getExportSummaries(): Promise<ExportSummary[]> {
  return (await api.get<ExportSummary[]>("/api/exams/final-marks/export-summaries")).data;
}
export async function getAssignments(id: string, page: number): Promise<AssignmentOverview> {
  return (await api.get<AssignmentOverview>(`/api/review-assignments/exams/${encodeURIComponent(id)}`, { params: { page } })).data;
}
export async function distributeAssignments(id: string, facultyUserIds: string[]): Promise<{ assignedCount: number }> {
  return (await api.post<{ assignedCount: number }>(`/api/review-assignments/exams/${encodeURIComponent(id)}/distribute`, { facultyUserIds })).data;
}
export async function reassignSubmission(id: string, submissionId: string, facultyUserId: string): Promise<ReviewAssignment> {
  return (await api.put<ReviewAssignment>(`/api/review-assignments/exams/${encodeURIComponent(id)}/submissions/${encodeURIComponent(submissionId)}`, { facultyUserId })).data;
}
