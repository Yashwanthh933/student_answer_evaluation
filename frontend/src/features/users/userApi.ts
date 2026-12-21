import { api } from "@/lib/api/client";
import type { CreateUserRequest, ManagedUser, UserActivity } from "./userTypes";

export async function getManagedUsers(): Promise<ManagedUser[]> {
  return (await api.get<ManagedUser[]>("/api/users")).data;
}

export async function getUserActivity(): Promise<UserActivity[]> {
  return (await api.get<UserActivity[]>("/api/users/activity")).data;
}

export async function createManagedUser(request: CreateUserRequest): Promise<ManagedUser> {
  return (await api.post<ManagedUser>("/api/users", request)).data;
}

export async function setUserEnabled(username: string, enabled: boolean): Promise<void> {
  await api.post("/api/users/enabled", { username, enabled });
}

export async function resetUserPassword(username: string, temporaryPassword: string): Promise<void> {
  await api.post("/api/users/reset-password", { username, temporaryPassword });
}
