import { api } from "@/lib/api/client";
import type { HealthStatus, ModelSettings, RuntimeStatus } from "./systemTypes";

export async function getModelSettings(): Promise<ModelSettings> {
  return (await api.get<ModelSettings>("/api/settings")).data;
}

export async function selectModel(modelId: string): Promise<ModelSettings> {
  return (await api.post<ModelSettings>("/api/settings", { modelId })).data;
}

export async function saveModelCredential(modelId: string, apiKey: string): Promise<ModelSettings> {
  return (await api.put<ModelSettings>(`/api/settings/models/${encodeURIComponent(modelId)}/credential`, { apiKey })).data;
}

export async function clearModelCredential(modelId: string): Promise<ModelSettings> {
  return (await api.delete<ModelSettings>(`/api/settings/models/${encodeURIComponent(modelId)}/credential`)).data;
}

export async function getRuntimeStatus(): Promise<RuntimeStatus> {
  return (await api.get<RuntimeStatus>("/api/admin/system-status")).data;
}

export async function getHealthStatus(): Promise<HealthStatus> {
  return (await api.get<HealthStatus>("/actuator/health", {
    validateStatus: (status) => status === 200 || status === 503,
  })).data;
}
