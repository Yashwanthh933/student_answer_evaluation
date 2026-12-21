export interface FacultyProfile {
  username: string;
  displayName: string;
  primaryDepartment: string;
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
  temporaryPassword: string;
}

export interface FacultyImportResult {
  branch: string;
  rows: FacultyImportRow[];
  temporaryCredentials: TemporaryCredential[];
}
