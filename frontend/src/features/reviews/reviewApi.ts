import { api } from "@/lib/api/client";
import type { FinalResult } from "@/features/evaluation/evaluationTypes";
import type { ReviewDetail, ReviewList, ReviewMarkRequest } from "./reviewTypes";

export async function getReviews(page: number): Promise<ReviewList> {
  return (await api.get<ReviewList>("/api/my-reviews", { params: { page } })).data;
}

export async function getReview(id: string): Promise<ReviewDetail> {
  return (await api.get<ReviewDetail>(`/api/my-reviews/${encodeURIComponent(id)}`)).data;
}

export async function saveReviewMark(id: string, request: ReviewMarkRequest): Promise<ReviewDetail> {
  return (await api.post<ReviewDetail>(`/api/my-reviews/${encodeURIComponent(id)}/marks`, request)).data;
}

export async function approveReview(id: string): Promise<FinalResult> {
  return (await api.post<FinalResult>(`/api/my-reviews/${encodeURIComponent(id)}/approve`)).data;
}
