import { api } from "@/lib/api/client";
import type { Rubric, RubricExam } from "./rubricTypes";

export async function getRubricExams(): Promise<RubricExam[]> {
  return (await api.get<RubricExam[]>("/api/rubrics/exams")).data;
}

export async function getRubric(examId: string): Promise<Rubric> {
  return (await api.get<Rubric>(`/api/rubrics/exams/${encodeURIComponent(examId)}`)).data;
}

export async function saveRubric(examId: string, rubricText: string): Promise<Rubric> {
  return (await api.post<Rubric>(`/api/rubrics/exams/${encodeURIComponent(examId)}`, { rubricText })).data;
}
