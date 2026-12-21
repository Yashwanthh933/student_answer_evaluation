import { api } from "@/lib/api/client";
import type { ProcessingDashboard, ProcessingJobs, QueuedJob } from "./processingTypes";

export async function getProcessingDashboard(): Promise<ProcessingDashboard> {
  return (await api.get<ProcessingDashboard>("/api/processing/dashboard")).data;
}

export async function getProcessingJobs(query: string): Promise<ProcessingJobs> {
  return (await api.get<ProcessingJobs>(`/api/processing/jobs${query ? `?${query}` : ""}`)).data;
}

export async function retryJob(id: string): Promise<QueuedJob> {
  return (await api.post<QueuedJob>(`/api/processing/jobs/${encodeURIComponent(id)}/retry`)).data;
}

export async function getJob(id: string): Promise<QueuedJob> {
  return (await api.get<QueuedJob>(`/api/transcriptions/jobs/${encodeURIComponent(id)}`)).data;
}
