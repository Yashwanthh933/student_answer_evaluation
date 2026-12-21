import { api } from "@/lib/api/client";
import type { FinalResult } from "@/features/evaluation/evaluationTypes";

export interface CorrectionRequest {
  question: string;
  marks: number;
  reason: string;
}

export async function correctFinalMark(id: string, request: CorrectionRequest): Promise<FinalResult> {
  return (await api.post<FinalResult>(`/api/review-results/${encodeURIComponent(id)}/marks`, request)).data;
}
