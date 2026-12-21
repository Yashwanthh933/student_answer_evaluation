import type { UserRole } from "@/lib/auth/types";

export interface ManagedUser {
  id: string;
  username: string;
  displayName: string;
  role: UserRole;
  branchScope: string | null;
  enabled: boolean;
  mustChangePassword: boolean;
  createdByUsername: string | null;
  createdAt: string;
  lastLoginAt: string | null;
}

export interface UserActivity {
  actorUsername: string;
  action: string;
  targetUsername: string;
  createdAt: string;
}

export interface CreateUserRequest {
  username: string;
  displayName: string;
  role: UserRole;
  branchScope: string | null;
  initialPassword: string;
}
