import { useState } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { MonitorCog, RefreshCw } from "lucide-react";
import { Link, useSearchParams } from "react-router-dom";
import { useForm } from "react-hook-form";
import { zodResolver } from "@hookform/resolvers/zod";
import { z } from "zod";
import { Alert, AlertDescription, AlertTitle } from "@/components/ui/alert";
import { Button } from "@/components/ui/button";
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from "@/components/ui/card";
import { Skeleton } from "@/components/ui/skeleton";
import { JobStatusBadge } from "./JobStatusBadge";
import { getProcessingDashboard, getProcessingJobs, retryJob } from "./processingApi";
import type { ExamProgress, ProcessingFilters, ProcessingJob } from "./processingTypes";
import { JOB_STATUSES, JOB_TYPES, jobCanRetry, processingFilters, processingQuery } from "./processingWorkflow";

const filterSchema = z.object({
  status: z.enum(["", "QUEUED", "RUNNING", "SUCCEEDED", "FAILED"]),
  type: z.enum(["", "READ", "MARK"]), examId: z.string(),
});

export function ProcessingPage({ readOnly }: { readOnly: boolean }) {
  const [params, setParams] = useSearchParams();
  const filters = processingFilters(params);
  const query = processingQuery(filters);
  const client = useQueryClient();
  const [message, setMessage] = useState("");
  const dashboard = useQuery({ queryKey: ["processing", "dashboard"], queryFn: getProcessingDashboard });
  const jobs = useQuery({ queryKey: ["processing", "jobs", query], queryFn: () => getProcessingJobs(query) });
  const retry = useMutation({
    mutationFn: retryJob,
    onSuccess: (job) => {
      setMessage(`Retry queued · ${job.id}`);
      void client.invalidateQueries({ queryKey: ["processing"] });
    },
  });
  function changeFilters(next: ProcessingFilters) {
    setMessage("");
    retry.reset();
    setParams(processingQuery(next));
  }
  function refresh() {
    void dashboard.refetch();
    void jobs.refetch();
  }
  const counts = dashboard.data?.dashboard.counts;
  const page = jobs.data?.page;
  const totalPages = page ? Math.max(1, Math.ceil(page.totalJobs / page.pageSize)) : 1;

  return <div className="page-stack">
    <section className="page-heading"><div className="page-icon"><MonitorCog size={22} aria-hidden="true" /></div>
      <div><span className="eyebrow">AUTOMATIC PROCESSING</span><h1>Processing</h1>
        <p>Track reading and marking jobs and progress by examination.</p></div>
    </section>
    <Card><CardHeader><CardTitle>Jobs by status</CardTitle></CardHeader><CardContent>
      {dashboard.isPending ? <Skeleton className="h-20 w-full" /> : dashboard.isError ? (
        <Alert variant="destructive"><AlertTitle>Could not load dashboard</AlertTitle><AlertDescription>{dashboard.error.message}</AlertDescription></Alert>
      ) : counts && <div className="submission-count-grid">{([
        ["Queued", counts.queued], ["Running", counts.running], ["Succeeded", counts.succeeded], ["Failed", counts.failed],
      ] as const).map(([label, count]) => <div className="submission-count" key={label}><span>{label}</span><strong>{count}</strong></div>)}</div>}
    </CardContent></Card>
    <Card><CardHeader><CardTitle>Processing jobs</CardTitle><CardDescription>Filter the job history or refresh the latest status.</CardDescription></CardHeader>
      <CardContent className="space-y-4">
        <ProcessingFilterForm key={`${filters.status}|${filters.type}|${filters.examId}`} filters={filters}
          exams={dashboard.data?.dashboard.exams ?? []} onApply={(next) => changeFilters({ ...next, page: 0 })} onRefresh={refresh} />
        {message && <p className="scanner-success" role="status">{message}</p>}
        {retry.isError && <Alert variant="destructive"><AlertTitle>Could not queue retry</AlertTitle><AlertDescription>{retry.error.message}</AlertDescription></Alert>}
        {jobs.isPending ? <Skeleton className="h-24 w-full" /> : jobs.isError ? (
          <Alert variant="destructive"><AlertTitle>Could not load jobs</AlertTitle><AlertDescription>{jobs.error.message}</AlertDescription>
            <Button className="mt-2" variant="secondary" onClick={() => void jobs.refetch()}>Try again</Button></Alert>
        ) : page && <>
          {!page.jobs.length ? <p className="scanner-empty">No jobs match these filters.</p> : (
            <div className="submission-table-wrap"><table className="submission-table"><thead><tr>
              <th>Submission</th><th>Exam</th><th>Type</th><th>Status</th><th>Attempts</th><th>Model used</th><th>Timing</th><th>Failure</th>
              {!readOnly && jobs.data.canRetry && <th>Action</th>}
            </tr></thead><tbody>{page.jobs.map((job) => <JobRow key={job.jobId} job={job} readOnly={readOnly}
              canRetry={!readOnly && jobs.data.canRetry} retrying={retry.isPending} onRetry={() => { setMessage(""); retry.mutate(job.jobId); }} />)}</tbody></table></div>
          )}
          <div className="submission-pagination">
            <Button variant="secondary" size="sm" disabled={page.page === 0} onClick={() => changeFilters({ ...filters, page: page.page - 1 })}>Previous</Button>
            <span>Page {page.page + 1} of {totalPages} · {page.totalJobs} jobs</span>
            <Button variant="secondary" size="sm" disabled={page.page + 1 >= totalPages} onClick={() => changeFilters({ ...filters, page: page.page + 1 })}>Next</Button>
          </div>
        </>}
      </CardContent>
    </Card>
    <Card><CardHeader><CardTitle>Progress by exam</CardTitle></CardHeader><CardContent>
      {dashboard.isPending ? <Skeleton className="h-16 w-full" /> : dashboard.isError ? <p className="field-error">{dashboard.error.message}</p>
        : !dashboard.data.dashboard.exams.length ? <p className="scanner-empty">No exams found.</p> : (
          <div className="submission-table-wrap"><table className="submission-table"><thead><tr>
            <th>Exam</th><th>Identified</th><th>Read</th><th>Marked</th><th>Failed</th>
          </tr></thead><tbody>{dashboard.data.dashboard.exams.map((exam) => <tr key={exam.examId}>
            <td>{examLabel(exam)}</td><td>{exam.identified}</td><td>{exam.read}</td><td>{exam.marked}</td><td>{exam.failed}</td>
          </tr>)}</tbody></table></div>
        )}
    </CardContent></Card>
  </div>;
}

function examLabel(exam: ExamProgress): string {
  return `${exam.examName} · ${exam.subjectName} · ${exam.branch} · Year ${exam.year}`;
}

function ProcessingFilterForm({ filters, exams, onApply, onRefresh }: {
  filters: ProcessingFilters; exams: ExamProgress[]; onApply: (filters: Omit<ProcessingFilters, "page">) => void; onRefresh: () => void;
}) {
  const form = useForm<z.infer<typeof filterSchema>>({ resolver: zodResolver(filterSchema),
    defaultValues: { status: filters.status, type: filters.type, examId: filters.examId } });
  return <form className="space-y-3" onSubmit={form.handleSubmit(onApply)}>
    <div className="exam-form-grid">
      <label className="exam-field">Status<select {...form.register("status")}><option value="">All statuses</option>
        {JOB_STATUSES.map((value) => <option key={value} value={value}>{value}</option>)}</select></label>
      <label className="exam-field">Type<select {...form.register("type")}><option value="">All types</option>
        {JOB_TYPES.map((value) => <option key={value} value={value}>{value}</option>)}</select></label>
      <label className="exam-field">Exam<select {...form.register("examId")}><option value="">All exams</option>
        {filters.examId && !exams.some((exam) => exam.examId === filters.examId) && <option value={filters.examId}>Selected exam</option>}
        {exams.map((exam) => <option key={exam.examId} value={exam.examId}>{examLabel(exam)}</option>)}</select></label>
    </div>
    <div className="flex flex-wrap gap-2"><Button type="submit">Apply filters</Button>
      <Button variant="secondary" onClick={onRefresh}><RefreshCw size={15} /> Refresh</Button></div>
  </form>;
}

function JobRow({ job, readOnly, canRetry, retrying, onRetry }: {
  job: ProcessingJob; readOnly: boolean; canRetry: boolean; retrying: boolean; onRetry: () => void;
}) {
  const time = (value: string | null) => value ? new Date(value).toLocaleString() : "—";
  return <tr>
    <td><Link className="scanner-link break-all" to={`/workspace/${readOnly ? "saved-results" : "read-mark"}?submission=${encodeURIComponent(job.submissionId)}`}>
      {job.submissionId}</Link></td>
    <td>{job.examName} · {job.subjectName} · {job.branch} · Year {job.year}</td>
    <td>{job.type === "MARK" ? `Mark · ${job.markMode === "RUBRIC" ? "rubric" : "no rubric"}` : "Read"}</td>
    <td><JobStatusBadge status={job.status} /></td><td>{job.attempts}</td>
    <td>{job.modelProvider ? `${job.modelProvider} · ${job.modelName ?? "—"}` : job.attempts ? "No model recorded" : "Not started"}</td>
    <td><p>Queued {time(job.createdAt)}</p><p>Started {time(job.startedAt)}</p><p>Finished {time(job.finishedAt)}</p></td>
    <td>{job.failureReason || "—"}</td>
    {canRetry && <td>{jobCanRetry(job.status, job.retried, canRetry)
      ? <Button size="sm" variant="secondary" disabled={retrying} onClick={onRetry}>Retry</Button> : job.retried ? "Retried" : "—"}</td>}
  </tr>;
}
