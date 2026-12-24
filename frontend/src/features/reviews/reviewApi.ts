import { api } from "@/lib/api/client";
import type { FinalResult } from "@/features/evaluation/evaluationTypes";
import type { ReviewDetail, ReviewList, ReviewMarkInput } from "./reviewTypes";

export async function getReviews(page: number): Promise<ReviewList> {
  return (await api.get<ReviewList>("/api/my-reviews", { params: { page } })).data;
}

export async function getReview(id: string): Promise<ReviewDetail> {
  return (await api.get<ReviewDetail>(`/api/my-reviews/${encodeURIComponent(id)}`)).data;
}

export async function submitReviewMarks(id: string, marks: ReviewMarkInput[]): Promise<FinalResult> {
  return (await api.post<FinalResult>(`/api/my-reviews/${encodeURIComponent(id)}/marks/batch`, marks)).data;
}
