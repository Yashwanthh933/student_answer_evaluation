export type ReviewStatus = "ASSIGNED" | "IN_REVIEW" | "FINALIZED";
export type MarkSource = "AI" | "FACULTY";

export interface ReviewItem {
  submissionNumber: string;
  examName: string;
  subjectName: string;
  status: ReviewStatus;
}

export interface ReviewList {
  page: number;
  pageSize: number;
  totalItems: number;
  totalPages: number;
  items: ReviewItem[];
}

export interface ReviewQuestion {
  question: string;
  transcribedText: string | null;
  aiMarks: number;
  explanation: string | null;
  currentMarks: number;
  maximumMarks: number;
  source: MarkSource;
  countedUnderChoiceRules: boolean;
}

export interface ReviewDetail {
  submissionNumber: string;
  pages: { pageNumber: number; imageUrl: string }[];
  questions: ReviewQuestion[];
  totalAwarded: number;
  totalMaximum: number;
  choiceRulesApplied: boolean;
  newerAiResultExists: boolean;
  status: ReviewStatus;
}

export interface ReviewMarkInput {
  question: string;
  marks: number;
}
