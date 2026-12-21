export interface StudentDetails {
  id: string;
  rollNumber: string;
  name: string | null;
  branch: string;
  yearOfStudy: number | null;
  section: string | null;
}

export interface StudentCheck {
  found: boolean;
  student: StudentDetails | null;
  suggestions: string[];
  branchYearMismatch: boolean;
  duplicateSubmissionId: string | null;
}

export interface ConfirmRequest {
  rollNumber: string;
  confirmBranchYearMismatch: boolean;
  confirmDuplicate: boolean;
}
