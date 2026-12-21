import type { MarkingInputs, ReadingRun } from "./evaluationTypes";

export function markingPaper(inputs: MarkingInputs, legacyPaperId: string): string | null {
  if (inputs.legacyPlaceholder) return inputs.legacyPapers.find((paper) => paper.id === legacyPaperId)?.id ?? null;
  return (inputs.submissionPaper ?? inputs.currentPaper)?.id ?? null;
}

export function canMark(inputs: MarkingInputs, legacyPaperId: string, withRubric: boolean): boolean {
  return Boolean(inputs.latestReading?.succeeded && markingPaper(inputs, legacyPaperId) && (!withRubric || inputs.rubricSaved));
}

export function groupReadingAnswers(run: ReadingRun): { question: string; texts: string[] }[] {
  const groups = new Map<string, string[]>();
  for (const answer of run.answers) {
    groups.set(answer.q, [...(groups.get(answer.q) ?? []), answer.text]);
  }
  return [...groups].map(([question, texts]) => ({ question, texts }));
}

export function markingKind(runType: string): string {
  return runType === "rubric" ? "Rubric" : "No rubric";
}
