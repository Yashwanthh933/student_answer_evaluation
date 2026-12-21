import { useState } from "react";
import { useQuery, useQueryClient } from "@tanstack/react-query";
import { BookOpenCheck, ChevronDown, FileText } from "lucide-react";
import { Link } from "react-router-dom";
import { Alert, AlertDescription, AlertTitle } from "@/components/ui/alert";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from "@/components/ui/card";
import { Skeleton } from "@/components/ui/skeleton";
import { ChoiceRulesPanel } from "./ChoiceRulesPanel";
import { ExamForm } from "./ExamForm";
import { getExams, getExamReference, getExamScope, getExportSummaries } from "./examApi";
import type { ControllerScope, Exam, ExamReference, ExportSummary } from "./examTypes";
import { examTypeLabel } from "./examWorkflow";
import { ReviewAssignmentsPanel } from "./ReviewAssignmentsPanel";

export function ExamsPage() {
  const client = useQueryClient();
  const [message, setMessage] = useState("");
  const scope = useQuery({ queryKey: ["exams", "scope"], queryFn: getExamScope });
  const reference = useQuery({ queryKey: ["exams", "reference"], queryFn: getExamReference });
  const exams = useQuery({ queryKey: ["exams", "list"], queryFn: getExams });
  const exports = useQuery({
    queryKey: ["exams", "exports"], queryFn: getExportSummaries, enabled: scope.isSuccess && !scope.data.branchScoped,
  });

  function saved(exam: Exam) {
    setMessage(`${exam.name} saved.`);
    void client.invalidateQueries({ queryKey: ["exams", "list"] });
    void client.invalidateQueries({ queryKey: ["exams", "paper-list"] });
    void client.invalidateQueries({ queryKey: ["exams", "exports"] });
  }

  return <div className="page-stack">
    <section className="page-heading"><div className="page-icon"><BookOpenCheck size={22} aria-hidden="true" /></div>
      <div><span className="eyebrow">EXAM MANAGEMENT</span><h1>Exams</h1>
        <p>{scope.data?.branchScoped ? `Manage examinations for ${scope.data.branch}.` : "Create and manage examinations and their related workflows."}</p>
      </div>
    </section>
    {(scope.isPending || reference.isPending) ? <Skeleton className="h-40 w-full" /> : scope.isError || reference.isError ? (
      <Alert variant="destructive"><AlertTitle>Could not load exam options</AlertTitle>
        <AlertDescription>{scope.error?.message ?? reference.error?.message}</AlertDescription>
        <Button className="mt-2" variant="secondary" onClick={() => { void scope.refetch(); void reference.refetch(); }}>Try again</Button>
      </Alert>
    ) : <>
      <Card><CardHeader><CardTitle>Create an exam</CardTitle>
        <CardDescription>Choose a regulation and a subject from the curriculum catalog. R23 course mappings are available across the listed B.Tech programmes.</CardDescription></CardHeader>
        <CardContent><ExamForm reference={reference.data} scope={scope.data} onSaved={saved} /></CardContent>
      </Card>
      {message && <p role="status" className="text-sm font-semibold text-emerald-800">{message}</p>}
      <Card><CardHeader><CardTitle>Exam list</CardTitle>
        <CardDescription>{exams.data ? `${exams.data.length} examinations` : "Examination records"}</CardDescription></CardHeader>
        <CardContent className="space-y-3">
          {exams.isPending ? <Skeleton className="h-24 w-full" /> : exams.isError ? (
            <Alert variant="destructive"><AlertTitle>Could not load exams</AlertTitle><AlertDescription>{exams.error.message}</AlertDescription>
              <Button className="mt-2" variant="secondary" onClick={() => void exams.refetch()}>Try again</Button></Alert>
          ) : !exams.data.length ? <p className="scanner-empty">No exams have been created.</p> :
            exams.data.map((exam) => <ExamCard key={exam.id} exam={exam} scope={scope.data} reference={reference.data}
              summary={exports.data?.find((item) => item.examId === exam.id)} exportError={exports.error?.message} onSaved={saved} />)}
        </CardContent>
      </Card>
    </>}
  </div>;
}

function ExamCard({ exam, scope, reference, summary, exportError, onSaved }: {
  exam: Exam; scope: ControllerScope; reference: ExamReference; summary?: ExportSummary; exportError?: string; onSaved: (exam: Exam) => void;
}) {
  const [editing, setEditing] = useState(false);
  const [rules, setRules] = useState(false);
  const [assignments, setAssignments] = useState(false);
  return <article className="exam-card">
    <div className="exam-card-heading"><div><h3>{examTypeLabel(exam.examType, exam.name)} · {exam.subjectName}</h3>
      <p>{exam.regulation} · {exam.branch} · Year {exam.year} · {exam.semester == null ? "Semester unspecified" : `Semester ${exam.semester}`}</p>
      <p>Exam date · {exam.examDate}</p></div>
      <Badge className={exam.status === "OPEN" ? "border-emerald-200 bg-emerald-50 text-emerald-800" : "border-slate-200 bg-slate-50 text-slate-700"}>{exam.status === "OPEN" ? "Open" : "Closed"}</Badge>
    </div>
    <div className="flex flex-wrap gap-3">
      <Button asChild variant="secondary" size="sm"><Link to={`/workspace/question-papers?exam=${encodeURIComponent(exam.id)}`}>
        <FileText size={15} /> Question paper
      </Link></Button>
      {!scope.branchScoped && <Link className="scanner-link" to={`/workspace/roll-call?examId=${encodeURIComponent(exam.id)}`}>Open roll call</Link>}
    </div>
    <details onToggle={(event) => setEditing(event.currentTarget.open)}><summary><ChevronDown size={16} /> Edit exam</summary>
      {editing && <div className="mt-4"><ExamForm exam={exam} reference={reference} scope={scope} onSaved={onSaved} /></div>}
    </details>
    {!scope.branchScoped && <>
      <details onToggle={(event) => setRules(event.currentTarget.open)}><summary><ChevronDown size={16} /> Marking structure and choice rules</summary>
        {rules && <div className="mt-4"><ChoiceRulesPanel examId={exam.id} structure={exam.markingStructure} /></div>}
      </details>
      <details onToggle={(event) => setAssignments(event.currentTarget.open)}><summary><ChevronDown size={16} /> Review assignments</summary>
        {assignments && <div className="mt-4"><ReviewAssignmentsPanel examId={exam.id} /></div>}
      </details>
      <div className="exam-export"><h4 className="font-semibold">Final marks export</h4>
        <p>{summary
          ? `${summary.finalizedCount} finalized · ${summary.finalizedWithoutStudentCount} without a linked student · ${summary.notFinalizedCount} not finalized.`
          : exportError ? `Counts unavailable. ${exportError}` : "Loading export counts…"}</p>
        <a className="scanner-link" href={`/api/exams/${encodeURIComponent(exam.id)}/final-marks.csv`} download>Download finalized marks CSV</a>
      </div>
    </>}
    <p className="text-xs text-muted-foreground">Created by {exam.createdByUsername} · {new Date(exam.createdAt).toLocaleString()}</p>
  </article>;
}
