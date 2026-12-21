import type { StudentDetails } from "@/lib/api/studentTypes";

export type SubmissionStatus = "SCANNED" | "IDENTIFIED";
export type ProcessingStage = "SCANNED" | "IDENTIFIED" | "READ" | "MARKED";
export type ProcessingState = "QUEUED" | "RUNNING" | "SUCCEEDED" | "FAILED" | "WAITING_FOR_RUBRIC";
export type JobType = "READ" | "MARK";
export type IdentityFilter = "" | "IDENTIFIED" | "NEEDS_STUDENT" | "FLAGGED";

export interface Submission {
  submissionId: string;
  examId: string;
  examName: string;
  subjectName: string;
  branch: string;
  year: number;
  semester: number | null;
  questionPaperName: string | null;
  scannerName: string;
  scannerUsername?: string;
  pageCount: number;
  submittedAt: string;
  status: SubmissionStatus;
  studentRollNumber: string | null;
  studentBranch: string | null;
  studentYear: number | null;
  studentSection: string | null;
  branchYearMismatch: boolean;
  duplicateForExam: boolean;
  evaluatorProvider?: string | null;
  evaluatorModel?: string | null;
  evaluatorSucceeded?: boolean | null;
  processingStage?: ProcessingStage | null;
  processingState?: ProcessingState | null;
  processingFailureReason?: string | null;
  processingJobType?: JobType | null;
}

export interface SubmissionList {
  scanner: boolean;
  examController: boolean;
  submissions: Submission[];
  page: number;
  size: number;
  hasNext: boolean;
}

export interface ExamOption {
  id: string;
  name: string;
  subjectName: string;
  branch: string;
  year: number;
  semester: number | null;
}

export interface FilterOptions {
  exams: ExamOption[];
  subjects: string[];
  branches: string[];
  years: number[];
  semesters: number[];
  sections: string[];
}

export interface SubmissionFilters {
  examId: string;
  subject: string;
  branch: string;
  year: string;
  semester: string;
  section: string;
  rollNumberPrefix: string;
  identityStatus: IdentityFilter;
}

export interface SubmissionPage {
  pageNumber: number;
  imageUrl: string;
}

export interface BrowseGroup {
  branch: string;
  year: number;
  semester: number | null;
  examId: string;
  examName: string;
  subjectName: string;
  submissionCount: number;
  identifiedCount: number;
  needsStudentCount: number;
}

export interface BrowseResponse {
  scanner: boolean;
  groups: BrowseGroup[];
}

export type StudentSummary = Omit<StudentDetails, "id">;

export interface StudentLinkDetails {
  submissionId: string;
  status: SubmissionStatus;
  student: StudentDetails | null;
  history: {
    oldStudent: StudentSummary;
    newStudent: StudentSummary;
    changedBy: string;
    changedAt: string;
  }[];
}

export interface CorrectionResult {
  submissionId: string;
  changed: boolean;
  student: StudentDetails;
}

export interface BranchExamOption {
  id: string;
  name: string;
  subjectName: string;
  courseCode: string | null;
  year: number;
  semester: number | null;
  examDate: string | null;
  status: string;
}

export interface BranchSubmission {
  submissionId: string;
  examName: string;
  subjectName: string;
  year: number;
  scannerName: string;
  pageCount: number;
  submittedAt: string;
  submissionStatus: SubmissionStatus;
  studentRollNumber: string | null;
  processingStage: ProcessingStage | null;
  processingState: ProcessingState | null;
  processingJobType: JobType | null;
}

export interface BranchSubmissions {
  branch: string;
  examId: string;
  examName: string;
  year: number;
  expectedStudents: number;
  scriptsSubmitted: number;
  missingStudents: number;
  unlinkedScripts: number;
  page: number;
  pageSize: number;
  totalSubmissions: number;
  submissions: BranchSubmission[];
}

export interface ControllerScope {
  branchScoped: boolean;
  branch: string | null;
}
