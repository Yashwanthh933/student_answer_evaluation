import { api } from "@/lib/api/client";
import type { SessionContext } from "./types";

export async function getSession(): Promise<SessionContext> {
  const response = await api.get<SessionContext>("/api/auth/session");
  return response.data;
}
