export type ExamType = "MID_TERM_1" | "MID_TERM_2" | "END_SEMESTER" | "LEGACY";
export type Regulation = "R23" | "R25";
export type ExamStatus = "OPEN" | "CLOSED";

export interface ExamReference {
  branches: string[];
  years: number[];
  semesters: number[];
}

export interface ControllerScope {
  branchScoped: boolean;
  branch: string | null;
}

export interface SubjectOffering {
  id: string;
  regulation: Regulation;
  branch: string;
  year: number;
  semester: number;
  subjectName: string;
  courseCode: string;
}

export interface MarkingStructure {
  examId: string;
  examName: string;
  rubricSaved: boolean;
  units: { label: string; maximumMarks: number }[];
  choiceRulesText: string | null;
  rubricWarnings: string[];
  choiceRuleWarnings: string[];
}

export interface Exam {
  id: string;
  name: string;
  examType: ExamType;
  regulation: Regulation;
  subjectName: string;
  subjectMappingId: string | null;
  courseCode: string | null;
  branch: string;
  year: number;
  semester: number | null;
  examDate: string;
  status: ExamStatus;
  createdByUsername: string;
  createdAt: string;
  markingStructure: MarkingStructure | null;
}

export interface ExamRequest {
  examType: ExamType;
  regulation: Regulation;
  subjectMappingId: string | null;
  branch: string;
  year: number;
  semester: number | null;
  examDate: string;
  status: ExamStatus;
  academicYear: string | null;
}

export interface ExportSummary {
  examId: string;
  finalizedCount: number;
  finalizedWithoutStudentCount: number;
  notFinalizedCount: number;
}

export interface FacultyOption {
  id: string;
  username: string;
  displayName: string;
}

export interface ReviewAssignment {
  submissionId: string;
  facultyId: string;
  facultyUsername: string;
  facultyDisplayName: string;
  assignedAt: string;
  status: "ASSIGNED" | "IN_REVIEW" | "FINALIZED";
}

export interface AssignmentOverview {
  examId: string;
  examName: string;
  faculty: FacultyOption[];
  unassignedMarkedSubmissions: number;
  activeAssignments: {
    page: number;
    pageSize: number;
    totalItems: number;
    totalPages: number;
    items: ReviewAssignment[];
  };
}
