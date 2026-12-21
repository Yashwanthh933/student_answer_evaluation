import { Badge } from "@/components/ui/badge";
import { MarkChangeForm } from "@/components/forms/MarkChangeForm";
import type { ReviewDetail, ReviewQuestion } from "./reviewTypes";

interface Props {
  question: ReviewQuestion;
  busy: boolean;
  error: string | null;
  onSave: (question: string, marks: number, reason: string) => Promise<ReviewDetail>;
}

export function ReviewQuestionCard({ question, busy, error, onSave }: Props) {
  return <article className="rounded-xl border border-border p-4 space-y-3">
    <div className="flex flex-wrap items-center gap-2">
      <h3 className="font-semibold text-lg">{question.question}</h3>
      <Badge>{question.countedUnderChoiceRules ? "Counts toward total" : "Does not count"}</Badge>
    </div>
    <div><h4 className="font-medium">Transcribed answer</h4>
      <p className="whitespace-pre-wrap break-words text-sm text-muted-foreground">{question.transcribedText || "No transcription text for this question."}</p></div>
    <p>AI marks · {question.aiMarks} / {question.maximumMarks}</p>
    <div><h4 className="font-medium">AI explanation</h4>
      <p className="whitespace-pre-wrap break-words text-sm text-muted-foreground">{question.explanation || "No explanation provided."}</p></div>
    <p className="text-sm text-muted-foreground">Current mark source · {question.source}</p>
    <MarkChangeForm initialMarks={question.currentMarks} maximumMarks={question.maximumMarks}
      busy={busy} error={error} buttonText="Save mark"
      onSave={(marks, reason) => onSave(question.question, marks, reason)} />
  </article>;
}
