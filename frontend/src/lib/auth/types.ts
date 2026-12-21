export type UserRole =
  | "SUPER_ADMIN"
  | "EXAM_CONTROLLER"
  | "BRANCH_EXAM_CONTROLLER"
  | "SCANNER"
  | "FACULTY";

export interface SessionContext {
  username: string;
  displayName: string;
  role: UserRole;
  branchScope: string | null;
  mustChangePassword: boolean;
}

export const ROLE_LABELS: Record<UserRole, string> = {
  SUPER_ADMIN: "Super Admin",
  EXAM_CONTROLLER: "Examination Controller",
  BRANCH_EXAM_CONTROLLER: "Branch Examination Controller",
  SCANNER: "Scanner",
  FACULTY: "Faculty",
};
