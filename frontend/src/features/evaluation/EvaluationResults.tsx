import { useState } from "react";
import { useQuery } from "@tanstack/react-query";
import { Link } from "react-router-dom";
import { FinalResultContent } from "@/features/final-marks/FinalResultContent";
import { Alert, AlertDescription, AlertTitle } from "@/components/ui/alert";
import { Button } from "@/components/ui/button";
import { Card, CardContent, CardHeader, CardTitle } from "@/components/ui/card";
import { Skeleton } from "@/components/ui/skeleton";
import { getFinalResult, getMarkingRun, getReadingRun } from "./evaluationApi";
import type { EvaluationDetail, MarkingRun, MarkingSummary, ReadingRun } from "./evaluationTypes";
import { groupReadingAnswers, markingKind } from "./evaluationWorkflow";

function runLabel(run: { provider: string; modelName: string; startedAt: string; succeeded: boolean }): string {
  return `${run.provider} · ${run.modelName} · ${new Date(run.startedAt).toLocaleString()} · ${run.succeeded ? "Succeeded" : "Failed"}`;
}

export function ReadingResults({ id, detail }: { id: string; detail: EvaluationDetail }) {
  const [selected, setSelected] = useState("");
  const history = useQuery({
    queryKey: ["evaluation", "reading", id, selected], queryFn: () => getReadingRun(id, selected), enabled: Boolean(selected),
  });
  const run = selected ? history.data : detail.latestRun;
  return <Card><CardHeader><CardTitle>Saved readings</CardTitle></CardHeader><CardContent className="space-y-4">
    {detail.runs.length > 0 && <label className="exam-field">Reading run<select value={selected} onChange={(event) => setSelected(event.target.value)}>
      <option value="">Latest reading</option>
      {detail.runs.filter((item) => item.id !== detail.latestRun?.id).map((item) =>
        <option key={item.id} value={item.id}>{runLabel(item)}</option>)}
    </select></label>}
    {selected && history.isPending ? <Skeleton className="h-16 w-full" /> : selected && history.isError ? (
      <Alert variant="destructive"><AlertTitle>Could not load reading</AlertTitle><AlertDescription>{history.error.message}</AlertDescription></Alert>
    ) : run ? <ReadingContent run={run} /> : <p className="scanner-empty">No reading has been saved yet.</p>}
  </CardContent></Card>;
}

function ReadingContent({ run }: { run: ReadingRun }) {
  const answers = groupReadingAnswers(run);
  return <div className="space-y-3">
    <p className="text-sm text-muted-foreground">{runLabel(run)}</p>
    {!run.succeeded ? <Alert variant="destructive"><AlertTitle>Reading failed</AlertTitle>
      <AlertDescription>{run.errorMessage || "The reading did not complete."}</AlertDescription></Alert>
      : !answers.length ? <p className="scanner-empty">The reading contains no answers.</p>
      : answers.map((answer) => <article className="evaluation-answer" key={answer.question}>
        <h3>{answer.question}</h3><p>{answer.texts.join("\n")}</p></article>)}
  </div>;
}

export function MarkingResults({ id, latest, runs }: { id: string; latest: MarkingRun | null; runs: MarkingSummary[] }) {
  const [selected, setSelected] = useState("");
  const history = useQuery({
    queryKey: ["evaluation", "marking", id, selected], queryFn: () => getMarkingRun(id, selected), enabled: Boolean(selected),
  });
  const run = selected ? history.data : latest;
  return <Card><CardHeader><CardTitle>Saved marking results</CardTitle></CardHeader><CardContent className="space-y-4">
    {runs.length > 0 && <label className="exam-field">Marking run<select value={selected} onChange={(event) => setSelected(event.target.value)}>
      <option value="">Latest marking</option>
      {runs.filter((item) => item.id !== latest?.id).map((item) =>
        <option key={item.id} value={item.id}>{markingKind(item.runType)} · {runLabel(item)}</option>)}
    </select></label>}
    {selected && history.isPending ? <Skeleton className="h-16 w-full" /> : selected && history.isError ? (
      <Alert variant="destructive"><AlertTitle>Could not load marking</AlertTitle><AlertDescription>{history.error.message}</AlertDescription></Alert>
    ) : run ? <MarkingContent run={run} /> : <p className="scanner-empty">No marking has been saved yet.</p>}
  </CardContent></Card>;
}

function MarkingContent({ run }: { run: MarkingRun }) {
  return <div className="space-y-3">
    <p className="text-sm text-muted-foreground">{markingKind(run.runType)} · {runLabel(run)}</p>
    {!run.succeeded ? <Alert variant="destructive"><AlertTitle>Marking failed</AlertTitle>
      <AlertDescription>{run.errorMessage || "The marking did not complete."}</AlertDescription></Alert> : <>
      {run.runType === "rubric" && <>
        {run.questionsWithoutRubric.length > 0 && <p className="scanner-warning">Questions without saved rubric criteria · {run.questionsWithoutRubric.join(", ")}</p>}
        <details className="evaluation-details"><summary>Rubric text used in this run</summary>
          <pre className="evaluation-text">{run.rubricText || "No rubric text recorded."}</pre></details>
      </>}
      {run.marks.length ? <div className="submission-table-wrap"><table className="submission-table">
        <thead><tr><th>Question</th><th>Maximum</th><th>Awarded</th><th>Explanation</th></tr></thead>
        <tbody>{run.marks.map((mark, index) => <tr key={index}><td>{mark.q}</td><td>{mark.maxMarks}</td>
          <td>{mark.marksAwarded}</td><td className="evaluation-text">{mark.explanation}</td></tr>)}</tbody>
      </table></div> : <p className="scanner-empty">No marked questions were returned.</p>}
      {run.scoredItems.length > 0 && <div className="submission-table-wrap"><table className="submission-table">
        <caption>Items counted toward the total</caption><thead><tr><th>Item</th><th>Marks</th><th>Status</th></tr></thead>
        <tbody>{run.scoredItems.map((item, index) => <tr key={index}><td>{item.label}</td><td>{item.awarded} / {item.maximum}</td>
          <td>{item.counted ? "Counted" : "Not counted"}</td></tr>)}</tbody></table></div>}
      <p className="scanner-summary"><strong>Total · {run.totalAwarded ?? "—"} / {run.totalMaximum ?? "—"}</strong></p>
      {run.unassigned.length > 0 && <details className="evaluation-details"><summary>Unassigned answers ({run.unassigned.length})</summary>
        <ul className="list-inside list-disc">{run.unassigned.map((answer, index) => <li key={index}>{answer}</li>)}</ul></details>}
    </>}
  </div>;
}

export function FinalResultPanel({ id, initiallyOpen = false }: { id: string; initiallyOpen?: boolean }) {
  const [open, setOpen] = useState(initiallyOpen);
  const result = useQuery({ queryKey: ["evaluation", "final", id], queryFn: () => getFinalResult(id), enabled: open });
  return <Card><CardHeader><CardTitle>Final marks</CardTitle></CardHeader><CardContent className="space-y-3">
    <Button variant="secondary" onClick={() => setOpen(!open)}>{open ? "Hide final marks" : "View final marks"}</Button>
    {open && (result.isPending ? <Skeleton className="h-16 w-full" /> : result.isError ? (
      <Alert variant="destructive"><AlertTitle>Could not load final marks</AlertTitle><AlertDescription>{result.error.message}</AlertDescription></Alert>
    ) : !result.data ? <p className="scanner-empty">Final marks have not been approved.</p> : <>
      <FinalResultContent result={result.data} />
      {result.data.canCorrect && <Link className="scanner-link" to={`/workspace/read-mark/${encodeURIComponent(id)}`}>Correct final marks</Link>}
    </>)}
  </CardContent></Card>;
}
