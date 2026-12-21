import { api } from "@/lib/api/client";
import type { FacultyImportResult, FacultyProfile } from "./facultyTypes";

export async function getFacultyProfiles(): Promise<FacultyProfile[]> {
  return (await api.get<FacultyProfile[]>("/api/faculty")).data;
}

export async function importFaculty(file: File): Promise<FacultyImportResult> {
  const form = new FormData();
  form.append("file", file);
  return (await api.post<FacultyImportResult>("/api/faculty/imports", form)).data;
}
