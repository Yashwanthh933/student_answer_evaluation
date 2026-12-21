import { api } from "@/lib/api/client";
import type { Exam } from "@/features/exams/examTypes";
import type { PaperReceipt, PaperState } from "./paperTypes";

export async function getPaperExams(): Promise<Exam[]> {
  return (await api.get<Exam[]>("/api/question-papers/exams")).data;
}
export async function getPaperState(examId: string): Promise<PaperState> {
  return (await api.get<PaperState>(`/api/question-papers/exams/${encodeURIComponent(examId)}`)).data;
}
export async function uploadPaper(examId: string, file: File): Promise<PaperReceipt> {
  const form = new FormData();
  form.append("file", file);
  const { data } = await api.post<PaperReceipt>(`/api/exams/${encodeURIComponent(examId)}/question-papers`, form);
  if (!data.paperId) throw new Error("No paper receipt was returned. Check the paper history before retrying.");
  return data;
}
