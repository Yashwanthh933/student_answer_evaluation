import { api } from "@/lib/api/client";
import type { StudentDetails } from "@/lib/api/studentTypes";
import type { RollCall } from "./rollCallTypes";

const examPath = (examId: string) => `/api/roll-call/exams/${encodeURIComponent(examId)}`;

export async function getRollCall(examId: string, page: number): Promise<RollCall> {
  return (await api.get<RollCall>(examPath(examId), { params: { page } })).data;
}

export async function getRollCallStudent(examId: string, studentId: string): Promise<StudentDetails> {
  return (await api.get<StudentDetails>(`${examPath(examId)}/students/${encodeURIComponent(studentId)}`)).data;
}
