export interface Student {
  id: string;
  rollNumber: string;
  name: string | null;
  branch: string;
  yearOfStudy: number | null;
  section: string | null;
  regulation: string | null;
  createdAt: string;
  updatedAt: string;
}

export type StudentSnapshot = Pick<Student, "rollNumber" | "name" | "branch" | "yearOfStudy" | "section"> & { regulation?: string | null };

export interface RosterGroup {
  branch: string;
  yearOfStudy: number | null;
  regulation: string | null;
  count: number;
}

export interface RosterDirectory { branches: string[]; groups: RosterGroup[] }
export interface RosterPage { totalCount: number; page: number; pageSize: number; students: Student[] }
export interface StudentUpdate {
  rollNumber: string;
  name: string | null;
  branch: string;
  yearOfStudy: number | null;
  section: string | null;
  regulation: string | null;
  updatedAt: string;
}

export interface StudentImportResult {
  addedCount: number;
  updatedCount: number;
  unchangedCount: number;
  rejectedCount: number;
  updated: { lineNumber: number; rollNumber: string; oldValues: StudentSnapshot; newValues: StudentSnapshot }[];
  rejected: { lineNumber: number; rollNumber: string | null; reason: string }[];
}

export interface StudentImport {
  id: string;
  uploadedBy: string;
  uploadedAt: string;
  sourceFilename: string;
  result: StudentImportResult;
}

export interface StudentList {
  totalCount: number;
  students: Student[];
}
