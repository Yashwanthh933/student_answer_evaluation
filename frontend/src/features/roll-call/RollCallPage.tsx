import type { ReactNode } from "react";
import { useQuery } from "@tanstack/react-query";
import { ClipboardList } from "lucide-react";
import { Link, useSearchParams } from "react-router-dom";
import { Alert, AlertDescription, AlertTitle } from "@/components/ui/alert";
import { Button } from "@/components/ui/button";
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from "@/components/ui/card";
import { Skeleton } from "@/components/ui/skeleton";
import type { StudentDetails } from "@/lib/api/studentTypes";
import { getSubmissionFilters } from "@/features/submissions/submissionApi";
import { getRollCall, getRollCallStudent } from "./rollCallApi";
import type { RollCallPage as Page } from "./rollCallTypes";
import { rollCallPage, rollCallPageCount, submissionLink } from "./rollCallWorkflow";

export function RollCallPage() {
  const [params, setParams] = useSearchParams();
  const examId = params.get("examId") ?? "";
  const studentId = params.get("studentId") ?? "";
  const page = rollCallPage(params.get("page"));
  const exams = useQuery({ queryKey: ["submissions", "filters"], queryFn: getSubmissionFilters });
  const result = useQuery({ queryKey: ["roll-call", examId, page], queryFn: () => getRollCall(examId, page), enabled: Boolean(examId) });
  const student = useQuery({
    queryKey: ["roll-call", "student", examId, studentId], queryFn: () => getRollCallStudent(examId, studentId),
    enabled: Boolean(examId && studentId),
  });

  function selectExam(id: string) {
    setParams(id ? { examId: id } : {});
  }
  function selectPage(next: number) {
    const nextParams = new URLSearchParams({ examId });
    if (next > 0) nextParams.set("page", String(next));
    setParams(nextParams);
  }
  function selectStudent(id: string) {
    const next = new URLSearchParams({ examId, page: String(page) });
    if (id) next.set("studentId", id);
    setParams(next);
  }
  const studentLink = (item: StudentDetails) => <button className="scanner-link" type="button" onClick={() => selectStudent(item.id)}>
    {item.rollNumber} · {item.name || "Name not recorded"}</button>;
  const scriptLink = (id: string, label: string) => <Link className="scanner-link" to={submissionLink(examId, id)}>{label}</Link>;

  return <div className="page-stack">
    <section className="page-heading"><div className="page-icon"><ClipboardList size={22} aria-hidden="true" /></div>
      <div><span className="eyebrow">EXAM MANAGEMENT</span><h1>Roll call</h1>
        <p>Review expected students, missing scripts and submission links for an exam.</p></div>
    </section>
    <Card><CardHeader><CardTitle>Choose an exam</CardTitle>
      <CardDescription>Expected students are registered in the exam branch and year.</CardDescription></CardHeader>
      <CardContent>
        {exams.isPending ? <Skeleton className="h-12 w-full" /> : exams.isError ? (
          <Alert variant="destructive"><AlertTitle>Could not load exams</AlertTitle><AlertDescription>{exams.error.message}</AlertDescription>
            <Button variant="secondary" onClick={() => void exams.refetch()}>Try again</Button></Alert>
        ) : !exams.data.exams.length ? <p className="scanner-empty">No exams are available.</p> : (
          <label className="exam-field">Exam<select value={examId} onChange={(event) => selectExam(event.target.value)}>
            <option value="">Choose an exam</option>
            {examId && !exams.data.exams.some((exam) => exam.id === examId) && <option value={examId}>Selected exam</option>}
            {exams.data.exams.map((exam) => <option key={exam.id} value={exam.id}>
              {exam.name} · {exam.subjectName} · {exam.branch} · Year {exam.year}</option>)}
          </select></label>
        )}
      </CardContent></Card>
    {examId && (result.isPending ? <Skeleton className="h-40 w-full" /> : result.isError ? (
      <Alert variant="destructive"><AlertTitle>Could not load roll call</AlertTitle><AlertDescription>{result.error.message}</AlertDescription>
        <Button variant="secondary" onClick={() => void result.refetch()}>Try again</Button></Alert>
    ) : result.data && <>
      <Card><CardHeader><CardTitle>{result.data.examName}</CardTitle>
        <CardDescription>{result.data.branch} · Year {result.data.year}</CardDescription></CardHeader>
        <CardContent><div className="submission-count-grid">
          {([["Expected", result.data.expectedCount], ["Received submissions", result.data.receivedCount],
            ["Missing students", result.data.missingStudents.totalCount], ["Duplicate students", result.data.duplicates.totalCount],
            ["Not linked", result.data.unlinkedSubmissions.totalCount], ["Outside branch or year", result.data.outsideStudents.totalCount]] as const)
            .map(([label, count]) => <div className="submission-count" key={label}><span>{label}</span><strong>{count}</strong></div>)}
        </div></CardContent></Card>
      {studentId && <Card><CardHeader><CardTitle>Student details</CardTitle></CardHeader><CardContent className="space-y-3">
        {student.isPending ? <Skeleton className="h-12 w-full" /> : student.isError ? (
          <p className="field-error">{student.error.message}</p>
        ) : student.data && <p>{student.data.rollNumber} · {student.data.name || "Name not recorded"} · {student.data.branch}
          {" · Year "}{student.data.yearOfStudy ?? "Not recorded"} · Section {student.data.section || "Not recorded"}</p>}
        <Button variant="secondary" onClick={() => selectStudent("")}>Back to roll call</Button>
      </CardContent></Card>}
      <RollCallSection title="Missing students" description="Expected students with no linked submission." page={result.data.missingStudents}
        headings={["Student", "Branch", "Year", "Section"]} row={(item) => [studentLink(item), item.branch, item.yearOfStudy ?? "Not recorded", item.section || "Not recorded"]}
        rowKey={(item) => item.id} empty="No expected students are missing." />
      <RollCallSection title="Duplicates" description="Students with two or more linked submissions." page={result.data.duplicates}
        headings={["Student", "Count", "Example submissions"]} row={(item) => [studentLink(item.student), item.submissionCount,
          <div key="links">{scriptLink(item.firstSubmissionId, "First submission")}{scriptLink(item.secondSubmissionId, "Second submission")}</div>]}
        rowKey={(item) => item.student.id} empty="No duplicate submissions." />
      <RollCallSection title="Not linked to a student" description="Submissions awaiting a student link." page={result.data.unlinkedSubmissions}
        headings={["Submission", "Submitted"]} row={(item) => [scriptLink(item.submissionId, item.submissionId), new Date(item.submittedAt).toLocaleString()]}
        rowKey={(item) => item.submissionId} empty="No unlinked submissions." />
      <RollCallSection title="Outside the exam branch or year" description="Linked students whose recorded branch or year differs." page={result.data.outsideStudents}
        headings={["Student", "Branch", "Year", "Submissions"]} row={(item) => [studentLink(item.student), item.student.branch,
          item.student.yearOfStudy ?? "Not recorded", scriptLink(item.firstSubmissionId, `${item.submissionCount} · View one`)]}
        rowKey={(item) => item.student.id} empty="No linked students outside the exam branch or year." />
      {rollCallPageCount(result.data) > 1 && <div className="submission-pagination">
        <Button variant="secondary" disabled={page === 0} onClick={() => selectPage(page - 1)}>Previous</Button>
        <span>Page {page + 1} of {rollCallPageCount(result.data)}</span>
        <Button variant="secondary" disabled={page + 1 >= rollCallPageCount(result.data)} onClick={() => selectPage(page + 1)}>Next</Button>
      </div>}
    </>)}
  </div>;
}

function RollCallSection<T>({ title, description, page, headings, row, rowKey, empty }: {
  title: string; description: string; page: Page<T>; headings: string[]; row: (item: T) => ReactNode[];
  rowKey: (item: T) => string; empty: string;
}) {
  return <Card><CardHeader><CardTitle>{title}</CardTitle><CardDescription>{description}</CardDescription></CardHeader>
    <CardContent>
      {!page.totalCount ? <p className="scanner-empty">{empty}</p> : !page.items.length ? <p className="scanner-empty">No records on this page.</p> : <>
        <p className="mb-3 text-sm text-muted-foreground">{page.totalCount} records</p>
        <div className="submission-table-wrap"><table className="submission-table"><thead><tr>
          {headings.map((heading) => <th scope="col" key={heading}>{heading}</th>)}
        </tr></thead><tbody>{page.items.map((item) => <tr key={rowKey(item)}>
          {row(item).map((cell, index) => <td key={headings[index]}>{cell}</td>)}
        </tr>)}</tbody></table></div>
      </>}
    </CardContent></Card>;
}
