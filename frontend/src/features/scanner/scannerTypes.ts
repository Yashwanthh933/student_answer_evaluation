import type { StudentDetails } from "@/lib/api/studentTypes";

export interface OpenExam {
  id: string;
  name: string;
  examType: "MID_TERM_1" | "MID_TERM_2" | "END_SEMESTER" | "LEGACY";
  regulation: "R23" | "R25";
  subjectName: string;
  courseCode: string | null;
  branch: string;
  year: number;
  semester: number | null;
  examDate: string | null;
  questionPaperName: string;
}

export interface ExamFilters {
  branches: string[];
  years: number[];
  semesters: number[];
}

export interface SelectedFilters {
  branch: string;
  year: string;
  semester: string;
}

export interface ScriptPage {
  id: number;
  file: File;
  previewUrl: string;
}

export interface UploadReceipt {
  submissionId: string;
  pageCount: number;
}

export interface ConfirmationPage {
  submissionId: string;
  examName: string;
  examBranch: string;
  examYear: number;
  firstPageImageUrl: string;
  status: string;
  student: StudentDetails | null;
  branchYearMismatch: boolean;
  duplicateForExam: boolean;
}

export interface ConfirmationResult {
  submissionId: string;
  status: string;
  student: StudentDetails;
  branchYearMismatch: boolean;
  duplicateForExam: boolean;
  duplicateSubmissionId: string | null;
}

