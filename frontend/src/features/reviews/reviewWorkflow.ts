import type { ReviewDetail, ReviewMarkInput, ReviewQuestion } from "./reviewTypes";

export function markInputError(value: string | undefined, maximumMarks: number): string | null {
  if (value === undefined) return null;
  if (value.trim() === "") return "Blank marks will be submitted as 0.";
  const marks = Number(value);
  if (!Number.isFinite(marks) || marks < 0 || marks > maximumMarks) {
    return `Enter a mark between 0 and ${maximumMarks}.`;
  }
  return null;
}

export function hasOutOfRangeMark(questions: ReviewQuestion[], drafts: Record<string, string>): boolean {
  return questions.some((question) => {
    const value = drafts[question.question];
    return value !== undefined && value.trim() !== ""
      && markInputError(value, question.maximumMarks) !== null;
  });
}

export function liveReviewTotal(detail: ReviewDetail, drafts: Record<string, string>): number {
  const adjustments = detail.questions.reduce((total, question) => {
    if (!question.countedUnderChoiceRules) return total;
    return total + submittedMark(drafts[question.question], question.currentMarks, question.maximumMarks)
      - question.currentMarks;
  }, 0);
  return Math.round((detail.totalAwarded + adjustments + Number.EPSILON) * 100) / 100;
}

export function batchMarks(questions: ReviewQuestion[], drafts: Record<string, string>): ReviewMarkInput[] {
  return questions.map((question) => ({
    question: question.question,
    marks: submittedMark(drafts[question.question], question.currentMarks, question.maximumMarks),
  }));
}

function submittedMark(value: string | undefined, fallback: number, maximumMarks: number): number {
  if (value === undefined) return fallback;
  if (value.trim() === "") return 0;
  const marks = Number(value);
  return Number.isFinite(marks) && marks >= 0 && marks <= maximumMarks ? marks : fallback;
}
