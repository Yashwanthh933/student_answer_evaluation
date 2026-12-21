import { Fragment } from "react";
import { MarkChangeForm } from "@/components/forms/MarkChangeForm";
import type { FinalResult } from "@/features/evaluation/evaluationTypes";

interface Props {
  result: FinalResult;
  onCorrect?: (question: string, marks: number, reason: string) => Promise<unknown>;
  busy?: boolean;
  error?: { question: string; message: string } | null;
  showHistory?: boolean;
}

export function FinalResultContent({ result, onCorrect, busy = false, error, showHistory = false }: Props) {
  const corrections = result.canCorrect && onCorrect;
  return <div className="space-y-4">
    <p className="text-sm">Approved by {result.approvedBy} · {new Date(result.approvedAt).toLocaleString()}</p>
    {result.marks.length === 0 ? <p className="scanner-empty">No final question marks are available.</p>
      : <div className="submission-table-wrap"><table className="submission-table">
        <thead><tr><th>Question</th><th>Marks</th><th>Status</th></tr></thead>
        <tbody>{result.marks.map((mark) => <Fragment key={mark.question}>
          <tr><td>{mark.question}</td><td>{mark.marks} / {mark.maximumMarks}</td>
            <td>{mark.counted ? "Counted" : "Not counted"}</td></tr>
          {corrections && <tr><td colSpan={3}>
            <details className="evaluation-details">
              <summary>Correct {mark.question}</summary>
              <div className="mt-3"><MarkChangeForm initialMarks={mark.marks} maximumMarks={mark.maximumMarks}
                busy={busy} error={error?.question === mark.question ? error.message : null} buttonText="Save correction"
                onSave={(marks, reason) => corrections(mark.question, marks, reason)} /></div>
            </details>
          </td></tr>}
        </Fragment>)}</tbody>
      </table></div>}
    <p className="scanner-summary"><strong>Total · {result.totalAwarded} / {result.totalMaximum}</strong></p>
    {(showHistory || result.history.length > 0) && <details className="evaluation-details" open={showHistory}>
      <summary>Correction history</summary>
      {result.history.length === 0 ? <p className="text-sm">No mark changes have been recorded.</p>
        : result.history.map((change, index) => <p className="evaluation-text" key={index}>
          {change.question} · {change.oldMarks} → {change.newMarks} · {change.reason} · {change.changedBy} · {change.changedAt}
        </p>)}
    </details>}
  </div>;
}
