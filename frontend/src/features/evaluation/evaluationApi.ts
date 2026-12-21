import { api } from "@/lib/api/client";
import type { QueuedJob } from "@/features/processing/processingTypes";
import type {
  EvaluationAction, EvaluationDetail, EvaluationSubmission, FinalResult, MarkingInputs, MarkingRun,
  MarkingSummary, ReadingRun,
} from "./evaluationTypes";

const readingPath = (id: string) => `/api/transcriptions/submissions/${encodeURIComponent(id)}`;
const markingPath = (id: string) => `/api/marking/submissions/${encodeURIComponent(id)}`;

export async function getEvaluationSubmissions(): Promise<EvaluationSubmission[]> {
  return (await api.get<EvaluationSubmission[]>("/api/transcriptions/submissions")).data;
}
export async function getEvaluationCapabilities(): Promise<{ canRun: boolean }> {
  return (await api.get<{ canRun: boolean }>("/api/transcriptions/capabilities")).data;
}
export async function getEvaluationDetail(id: string): Promise<EvaluationDetail> {
  return (await api.get<EvaluationDetail>(readingPath(id))).data;
}
export async function getReadingRun(id: string, runId: string): Promise<ReadingRun> {
  return (await api.get<ReadingRun>(`${readingPath(id)}/runs/${encodeURIComponent(runId)}`)).data;
}
export async function getMarkingInputs(id: string): Promise<MarkingInputs> {
  return (await api.get<MarkingInputs>(`${markingPath(id)}/inputs`)).data;
}
export async function getMarkingRuns(id: string): Promise<MarkingSummary[]> {
  return (await api.get<MarkingSummary[]>(`${markingPath(id)}/runs`)).data;
}
export async function getLatestMarking(id: string): Promise<{ latestRun: MarkingRun | null }> {
  return (await api.get<{ latestRun: MarkingRun | null }>(`${markingPath(id)}/latest`)).data;
}
export async function getMarkingRun(id: string, runId: string): Promise<MarkingRun> {
  return (await api.get<MarkingRun>(`${markingPath(id)}/runs/${encodeURIComponent(runId)}`)).data;
}
export async function queueEvaluation(id: string, action: EvaluationAction, paperId: string | null): Promise<QueuedJob> {
  if (action === "READ") return (await api.post<QueuedJob>(`${readingPath(id)}/read`)).data;
  const endpoint = action === "RUBRIC" ? "rubric-runs" : "runs";
  return (await api.post<QueuedJob>(`${markingPath(id)}/${endpoint}`, { questionPaperId: paperId })).data;
}
export async function getFinalResult(id: string): Promise<FinalResult | null> {
  const response = await api.get<FinalResult>(`/api/review-results/${encodeURIComponent(id)}`, {
    validateStatus: (status) => status === 200 || status === 404,
  });
  return response.status === 404 ? null : response.data;
}
