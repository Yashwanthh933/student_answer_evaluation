import { useState } from "react";
import { useQuery } from "@tanstack/react-query";
import { flexRender, getCoreRowModel, useReactTable, type ColumnDef } from "@tanstack/react-table";
import { ClipboardList } from "lucide-react";
import { Alert, AlertDescription, AlertTitle } from "@/components/ui/alert";
import { Button } from "@/components/ui/button";
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from "@/components/ui/card";
import { Skeleton } from "@/components/ui/skeleton";
import { getBranchExams, getBranchSubmissions, getControllerScope } from "./submissionApi";
import { processingTone, SubmissionStatusBadge } from "./SubmissionStatusBadge";
import type { BranchSubmission } from "./submissionTypes";
import { displayStatus, processingLabel } from "./submissionWorkflow";

const columns: ColumnDef<BranchSubmission>[] = [
  { accessorKey: "submissionId", header: "Submission", cell: ({ row }) => <span title={row.original.submissionId}>{row.original.submissionId.slice(0, 8)}</span> },
  { accessorKey: "studentRollNumber", header: "Student", cell: ({ row }) => row.original.studentRollNumber || "Not linked" },
  { accessorKey: "scannerName", header: "Scanner" },
  { accessorKey: "pageCount", header: "Pages" },
  { accessorKey: "submittedAt", header: "Submitted", cell: ({ row }) => new Date(row.original.submittedAt).toLocaleString() },
  { id: "status", header: "Submission status", cell: ({ row }) => <SubmissionStatusBadge
    label={displayStatus(row.original.submissionStatus)} tone={row.original.submissionStatus === "IDENTIFIED" ? "success" : "warning"} /> },
  { id: "processing", header: "Processing", cell: ({ row }) => <div className="space-y-1">
    <p>{displayStatus(row.original.processingStage)}</p>
    <SubmissionStatusBadge label={processingLabel(row.original.processingState, row.original.processingJobType)}
      tone={processingTone(row.original.processingState)} />
  </div> },
];

function BranchTable({ items }: { items: BranchSubmission[] }) {
  const table = useReactTable({ data: items, columns, getCoreRowModel: getCoreRowModel() });
  return <div className="submission-table-wrap"><table className="submission-table">
    <thead>{table.getHeaderGroups().map((group) => <tr key={group.id}>
      {group.headers.map((header) => <th scope="col" key={header.id}>{flexRender(header.column.columnDef.header, header.getContext())}</th>)}
    </tr>)}</thead>
    <tbody>{table.getRowModel().rows.map((row) => <tr key={row.id}>
      {row.getVisibleCells().map((cell) => <td key={cell.id}>{flexRender(cell.column.columnDef.cell, cell.getContext())}</td>)}
    </tr>)}</tbody>
  </table></div>;
}

export function BranchSubmissionsPage() {
  const [year, setYear] = useState("");
  const [examId, setExamId] = useState("");
  const [page, setPage] = useState(0);
  const scope = useQuery({ queryKey: ["branch-submissions", "scope"], queryFn: getControllerScope });
  const exams = useQuery({
    queryKey: ["branch-submissions", "exams", year],
    queryFn: () => getBranchExams(Number(year)), enabled: Boolean(year),
  });
  const submissions = useQuery({
    queryKey: ["branch-submissions", "list", examId, page],
    queryFn: () => getBranchSubmissions(examId, page), enabled: Boolean(examId),
  });
  const data = submissions.data;
  const pageCount = data ? Math.max(1, Math.ceil(data.totalSubmissions / data.pageSize)) : 1;
  return (
    <div className="page-stack">
      <section className="page-heading">
        <div className="page-icon"><ClipboardList size={22} aria-hidden="true" /></div>
        <div><span className="eyebrow">BRANCH WORKSPACE</span><h1>Branch submissions</h1>
          <p>{scope.data?.branch ? `Review submission progress for ${scope.data.branch}.` : "Review submission progress for your assigned branch."}</p>
        </div>
      </section>
      {scope.isError && <Alert variant="destructive"><AlertTitle>Could not load branch details</AlertTitle>
        <AlertDescription>{scope.error.message}</AlertDescription>
        <Button className="mt-2" variant="secondary" onClick={() => void scope.refetch()}>Try again</Button>
      </Alert>}
      <Card><CardHeader><CardTitle>Choose an examination</CardTitle></CardHeader>
        <CardContent className="space-y-4">
          <div className="grid gap-4 sm:grid-cols-2">
            <label className="scanner-field">Year
              <select value={year} onChange={(event) => { setYear(event.target.value); setExamId(""); setPage(0); }}>
                <option value="">Choose a year</option>
                {[1, 2, 3, 4].map((value) => <option key={value} value={value}>Year {value}</option>)}
              </select>
            </label>
            <label className="scanner-field">Examination
              <select value={examId} disabled={!year || exams.isPending || exams.isError || !exams.data?.length}
                onChange={(event) => { setExamId(event.target.value); setPage(0); }}>
                <option value="">{!year ? "Choose a year first" : exams.isPending ? "Loading examinations…" : exams.data?.length ? "Choose an examination" : "No examinations"}</option>
                {exams.data?.map((exam) => <option key={exam.id} value={exam.id}>
                  {exam.name} · {exam.subjectName} · {exam.courseCode || "No course code"}
                </option>)}
              </select>
            </label>
          </div>
          {year && exams.isError && <Alert variant="destructive"><AlertTitle>Could not load examinations</AlertTitle>
            <AlertDescription>{exams.error.message}</AlertDescription>
            <Button className="mt-2" variant="secondary" onClick={() => void exams.refetch()}>Try again</Button></Alert>}
          {year && exams.isSuccess && !exams.data.length && <p className="scanner-empty">No examinations are recorded for this year.</p>}
        </CardContent>
      </Card>
      {examId && (submissions.isPending ? <Skeleton className="h-48 w-full" /> : submissions.isError ? (
        <Alert variant="destructive"><AlertTitle>Could not load submissions</AlertTitle>
          <AlertDescription>{submissions.error.message}</AlertDescription>
          <Button className="mt-2" variant="secondary" onClick={() => void submissions.refetch()}>Try again</Button></Alert>
      ) : data && <>
        <Card><CardHeader><CardTitle>{data.examName}</CardTitle>
          <CardDescription>{data.branch} · Year {data.year}</CardDescription></CardHeader>
          <CardContent><div className="submission-count-grid">
            {[
              ["Expected students", data.expectedStudents], ["Scripts submitted", data.scriptsSubmitted],
              ["Missing students", data.missingStudents], ["Awaiting identity link", data.unlinkedScripts],
            ].map(([label, value]) => <div key={label} className="submission-count"><strong>{value}</strong><span>{label}</span></div>)}
          </div><p className="mt-3 text-sm text-muted-foreground">Missing students are registered in this branch and year without a linked submission.</p></CardContent>
        </Card>
        <Card><CardHeader><CardTitle>Submitted scripts</CardTitle>
          <CardDescription>{data.totalSubmissions} scripts</CardDescription></CardHeader>
          <CardContent>
            {data.submissions.length ? <BranchTable items={data.submissions} /> : <p className="scanner-empty">No scripts submitted for this examination.</p>}
            {pageCount > 1 && <div className="submission-pagination">
              <Button variant="secondary" size="sm" disabled={page === 0} onClick={() => setPage(page - 1)}>Previous</Button>
              <span>Page {page + 1} of {pageCount}</span>
              <Button variant="secondary" size="sm" disabled={page + 1 >= pageCount} onClick={() => setPage(page + 1)}>Next</Button>
            </div>}
          </CardContent>
        </Card>
      </>)}
    </div>
  );
}
