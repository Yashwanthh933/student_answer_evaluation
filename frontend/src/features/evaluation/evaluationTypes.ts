import type { QuestionPaper } from "@/features/question-papers/paperTypes";

export interface EvaluationSubmission { submissionId: string; pageCount: number }
export interface ReadingSummary { id: string; provider: string; modelName: string; startedAt: string; succeeded: boolean }
export interface ReadingRun extends ReadingSummary { answers: { q: string; text: string }[]; errorMessage: string | null }
export interface EvaluationDetail {
  submissionId: string;
  pages: { pageNumber: number; imageUrl: string }[];
  latestRun: ReadingRun | null;
  runs: ReadingSummary[];
}
export interface MarkingInputs {
  submissionId: string;
  examId: string;
  examName: string;
  subjectName: string;
  branch: string;
  year: number;
  semester: number | null;
  legacyPlaceholder: boolean;
  submissionPaper: QuestionPaper | null;
  currentPaper: QuestionPaper | null;
  legacyPapers: QuestionPaper[];
  rubricSaved: boolean;
  latestReading: ReadingRun | null;
}
export interface MarkingSummary extends ReadingSummary { runType: string }
export interface MarkingRun extends MarkingSummary {
  marks: { q: string; maxMarks: number; marksAwarded: number; explanation: string }[];
  unassigned: string[];
  rubricText: string | null;
  questionsWithoutRubric: string[];
  totalAwarded: number | null;
  totalMaximum: number | null;
  scoredItems: { label: string; awarded: number; maximum: number; attempted: boolean; counted: boolean }[];
  errorMessage: string | null;
}
export interface FinalResult {
  submissionNumber: string;
  marks: { question: string; marks: number; maximumMarks: number; counted: boolean }[];
  totalAwarded: number;
  totalMaximum: number;
  approvedBy: string;
  approvedAt: string;
  history: { question: string; oldMarks: number; newMarks: number; reason: string; changedBy: string; changedAt: string }[];
  canCorrect: boolean;
  facultyView: boolean;
}
export type EvaluationAction = "READ" | "NO_RUBRIC" | "RUBRIC";
