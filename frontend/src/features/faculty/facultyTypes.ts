export interface FacultyProfile {
  username: string;
  displayName: string;
  primaryDepartment: string;
  email: string | null;
  designation: string | null;
  branch: string;
  status: "ACTIVE" | "INACTIVE";
  addedToBranchAt: string;
}

export interface FacultyImportRow {
  lineNumber: number;
  username: string;
  status: "CREATED" | "UPDATED" | "REJECTED";
  message: string | null;
}

export interface TemporaryCredential {
  username: string;
  email: string;
  temporaryPassword: string;
}

export interface FacultyImportResult {
  branch: string;
  rows: FacultyImportRow[];
  temporaryCredentials: TemporaryCredential[];
}
