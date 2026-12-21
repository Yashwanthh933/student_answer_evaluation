import type { StudentDetails } from "@/lib/api/studentTypes";

export interface RollCallPage<T> {
  page: number;
  pageSize: number;
  totalCount: number;
  items: T[];
}

export interface DuplicateStudent {
  student: StudentDetails;
  submissionCount: number;
  firstSubmissionId: string;
  secondSubmissionId: string;
}

export interface UnlinkedSubmission {
  submissionId: string;
  submittedAt: string;
}

export interface OutsideStudent {
  student: StudentDetails;
  submissionCount: number;
  firstSubmissionId: string;
}

export interface RollCall {
  examId: string;
  examName: string;
  branch: string;
  year: number;
  expectedCount: number;
  receivedCount: number;
  missingStudents: RollCallPage<StudentDetails>;
  duplicates: RollCallPage<DuplicateStudent>;
  unlinkedSubmissions: RollCallPage<UnlinkedSubmission>;
  outsideStudents: RollCallPage<OutsideStudent>;
}
