import { useEffect, useState } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { Alert, AlertDescription, AlertTitle } from "@/components/ui/alert";
import { Button } from "@/components/ui/button";
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from "@/components/ui/card";
import { Skeleton } from "@/components/ui/skeleton";
import { JobStatusBadge } from "@/features/processing/JobStatusBadge";
import { getJob } from "@/features/processing/processingApi";
import { jobIsFinished } from "@/features/processing/processingWorkflow";
import { getEvaluationDetail, getLatestMarking, getMarkingInputs, getMarkingRuns, queueEvaluation } from "./evaluationApi";
import { MarkingResults, ReadingResults, FinalResultPanel } from "./EvaluationResults";
import type { EvaluationAction, MarkingInputs } from "./evaluationTypes";
import { canMark, markingPaper } from "./evaluationWorkflow";

export function EvaluationDetail({ id, canRun }: { id: string; canRun: boolean }) {
  const detail = useQuery({ queryKey: ["evaluation", "detail", id], queryFn: () => getEvaluationDetail(id) });
  const inputs = useQuery({ queryKey: ["evaluation", "inputs", id], queryFn: () => getMarkingInputs(id) });
  const latest = useQuery({ queryKey: ["evaluation", "latest", id], queryFn: () => getLatestMarking(id) });
  const runs = useQuery({ queryKey: ["evaluation", "runs", id], queryFn: () => getMarkingRuns(id) });
  if (detail.isPending || inputs.isPending || latest.isPending || runs.isPending) return <Skeleton className="h-40 w-full" />;
  const error = detail.error ?? inputs.error ?? latest.error ?? runs.error;
  if (error) return <Alert variant="destructive"><AlertTitle>Could not open submission</AlertTitle>
    <AlertDescription>{error.message}</AlertDescription><Button variant="secondary" onClick={() => {
      void detail.refetch(); void inputs.refetch(); void latest.refetch(); void runs.refetch();
    }}>Try again</Button></Alert>;
  if (!detail.data || !inputs.data || !latest.data || !runs.data) return null;
  return <>
    <Card><CardHeader><CardTitle>{inputs.data.examName} · {inputs.data.subjectName}</CardTitle>
      <CardDescription>{inputs.data.branch} · Year {inputs.data.year}{inputs.data.semester ? ` · Semester ${inputs.data.semester}` : ""}</CardDescription>
    </CardHeader><CardContent className="space-y-4">
      <p className="break-all text-sm">Submission {id}</p>
      <details className="evaluation-details"><summary>Submitted pages ({detail.data.pages.length})</summary>
        <div className="evaluation-pages">{detail.data.pages.map((page) => <a key={page.pageNumber} href={page.imageUrl}
          target="_blank" rel="noreferrer" className="submission-image-link">
          <img loading="lazy" src={page.imageUrl} alt={`Submitted page ${page.pageNumber}`} /><span>Page {page.pageNumber}</span>
        </a>)}</div>
      </details>
      {canRun && <EvaluationControls id={id} inputs={inputs.data} />}
    </CardContent></Card>
    <ReadingResults id={id} detail={detail.data} />
    <MarkingResults id={id} latest={latest.data.latestRun} runs={runs.data} />
    <FinalResultPanel id={id} />
  </>;
}

function EvaluationControls({ id, inputs }: { id: string; inputs: MarkingInputs }) {
  const client = useQueryClient();
  const [legacyPaperId, setLegacyPaperId] = useState("");
  const [jobId, setJobId] = useState("");
  const queue = useMutation({
    mutationFn: (action: EvaluationAction) => queueEvaluation(id, action, inputs.legacyPlaceholder ? markingPaper(inputs, legacyPaperId) : null),
    onSuccess: (job) => {
      client.setQueryData(["evaluation", "job", job.id], job);
      setJobId(job.id);
      void client.invalidateQueries({ queryKey: ["processing"] });
    },
  });
  const job = useQuery({
    queryKey: ["evaluation", "job", jobId], queryFn: () => getJob(jobId), enabled: Boolean(jobId),
    refetchInterval: (query) => query.state.data && jobIsFinished(query.state.data.status) ? false : 1000,
  });
  const status = job.data?.status;
  useEffect(() => {
    if (!status || !jobIsFinished(status)) return;
    for (const key of ["detail", "inputs", "latest", "runs"]) {
      void client.invalidateQueries({ queryKey: ["evaluation", key, id] });
    }
    void client.invalidateQueries({ queryKey: ["processing"] });
  }, [client, id, jobId, status]);
  const busy = queue.isPending || Boolean(jobId && (!status || !jobIsFinished(status)));
  const paper = markingPaper(inputs, legacyPaperId);
  return <div className="space-y-3">
    <h3 className="font-semibold">Processing actions</h3>
    {inputs.legacyPlaceholder ? <label className="exam-field">Question paper for older submission
      <select value={legacyPaperId} onChange={(event) => setLegacyPaperId(event.target.value)}>
        <option value="">Choose a question paper</option>
        {inputs.legacyPapers.map((item) => <option key={item.id} value={item.id}>{item.displayFilename}{item.replaced ? " · Replaced" : " · Current"}</option>)}
      </select></label> : <p className="text-sm">{inputs.submissionPaper ? "Saved paper" : "Current paper"} ·
        {(inputs.submissionPaper ?? inputs.currentPaper)?.displayFilename ?? " No paper available"}</p>}
    <p className="text-sm">{inputs.latestReading ? "A successful reading is available." : "Read the pages before marking."}
      {" "}{inputs.rubricSaved ? "A rubric is saved." : "No rubric is saved."}</p>
    <div className="flex flex-wrap gap-2">
      <Button disabled={busy} onClick={() => queue.mutate("READ")}>Read pages</Button>
      <Button variant="secondary" disabled={busy || !canMark(inputs, legacyPaperId, false)} onClick={() => queue.mutate("NO_RUBRIC")}>Mark without rubric</Button>
      <Button variant="secondary" disabled={busy || !canMark(inputs, legacyPaperId, true)} onClick={() => queue.mutate("RUBRIC")}>Mark with rubric</Button>
    </div>
    {!paper && <p className="text-sm">A question paper is required for marking.</p>}
    {queue.isError && <Alert variant="destructive"><AlertTitle>Could not queue work</AlertTitle><AlertDescription>{queue.error.message}</AlertDescription></Alert>}
    {jobId && <div className="scanner-summary" role="status">
      <strong>Job {jobId}</strong>{job.isError ? <span>Could not refresh job status. Check Processing for updates.</span>
        : status ? <span><JobStatusBadge status={status} /> {job.data?.failureReason}</span> : <span>Loading job status…</span>}
    </div>}
  </div>;
}
