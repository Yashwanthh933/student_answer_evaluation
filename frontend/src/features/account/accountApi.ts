import { api } from "@/lib/api/client";

export async function changePassword(currentPassword: string, newPassword: string): Promise<void> {
  await api.post("/api/auth/change-password", { currentPassword, newPassword });
}
