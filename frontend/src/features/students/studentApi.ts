import { api } from "@/lib/api/client";
import type { RosterDirectory, RosterPage, Student, StudentImport, StudentList, StudentUpdate } from "./studentTypes";

export async function getStudents(search: string): Promise<StudentList> {
  return (await api.get<StudentList>("/api/students", { params: search ? { search } : {} })).data;
}

export async function getStudentImports(): Promise<StudentImport[]> {
  return (await api.get<StudentImport[]>("/api/students/imports")).data;
}

export async function importStudents(file: File): Promise<StudentImport> {
  const data = new FormData();
  data.append("file", file);
  return (await api.post<StudentImport>("/api/students/imports", data)).data;
}

export async function getRosterDirectory(): Promise<RosterDirectory> {
  return (await api.get<RosterDirectory>("/api/students/groups")).data;
}

export async function getRosterPage(params: { branch: string; year: number; regulation?: string; search?: string; page: number }): Promise<RosterPage> {
  return (await api.get<RosterPage>("/api/students/roster", { params })).data;
}

export async function updateStudent(id: string, values: StudentUpdate): Promise<Student> {
  return (await api.put<Student>(`/api/students/${id}`, values)).data;
}

export async function deleteStudent(student: Student): Promise<void> {
  await api.delete(`/api/students/${student.id}`, { params: { updatedAt: student.updatedAt } });
}
