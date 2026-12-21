import { useRef } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { zodResolver } from "@hookform/resolvers/zod";
import { GraduationCap, Upload } from "lucide-react";
import { useForm } from "react-hook-form";
import { z } from "zod";
import { Alert, AlertDescription, AlertTitle } from "@/components/ui/alert";
import { Button } from "@/components/ui/button";
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from "@/components/ui/card";
import { Skeleton } from "@/components/ui/skeleton";
import { getStudentImports, importStudents } from "./studentApi";
import type { StudentImportResult } from "./studentTypes";
import { StudentDirectory } from "./StudentDirectory";
import { importCountText, snapshotText, studentCsvError } from "./studentWorkflow";

const fileSchema = z.object({ file: z.custom<File | null>().superRefine((file, context) => {
  const error = studentCsvError(file);
  if (error) context.addIssue({ code: "custom", message: error });
}) });

export function StudentsPage() {
  const history = useQuery({ queryKey: ["students", "imports"], queryFn: getStudentImports });

  return <div className="page-stack">
    <section className="page-heading"><div className="page-icon"><GraduationCap size={22} aria-hidden="true" /></div>
      <div><span className="eyebrow">ROSTER MANAGEMENT</span><h1>Students</h1>
        <p>Browse students by branch and academic year, and manage roster records.</p></div>
    </section>
    <StudentDirectory />
    <StudentImportForm />
    <Card><CardHeader><CardTitle>Import history</CardTitle></CardHeader><CardContent>
      {history.isPending ? <Skeleton className="h-16 w-full" /> : history.isError ? (
        <Alert variant="destructive"><AlertTitle>Could not load imports</AlertTitle><AlertDescription>{history.error.message}</AlertDescription>
          <Button className="mt-2" variant="secondary" onClick={() => void history.refetch()}>Try again</Button></Alert>
      ) : !history.data.length ? <p className="scanner-empty">No imports have been recorded.</p> : (
        <div className="space-y-3">{history.data.map((entry) => <details key={entry.id} className="submission-correction">
          <summary>{entry.sourceFilename} · {new Date(entry.uploadedAt).toLocaleString()} · {entry.uploadedBy}</summary>
          <ImportResult result={entry.result} />
        </details>)}</div>
      )}
    </CardContent></Card>
  </div>;
}

function StudentImportForm() {
  const client = useQueryClient();
  const fileInput = useRef<HTMLInputElement>(null);
  const form = useForm<z.infer<typeof fileSchema>>({ resolver: zodResolver(fileSchema), defaultValues: { file: null } });
  const mutation = useMutation({
    mutationFn: ({ file }: z.infer<typeof fileSchema>) => {
      if (!file) throw new Error("Choose a CSV file.");
      return importStudents(file);
    },
    onSuccess: () => {
      form.reset({ file: null });
      if (fileInput.current) fileInput.current.value = "";
      void client.invalidateQueries({ queryKey: ["students"] });
    },
  });
  return <Card><CardHeader><CardTitle>Import students</CardTitle>
    <CardDescription>Upload a CSV up to 15 MB. Roll number and branch are required. Name, year, section and regulation are optional.</CardDescription>
  </CardHeader><CardContent><form className="space-y-4" onSubmit={form.handleSubmit((values) => mutation.mutate(values))}>
    <p className="text-sm text-muted-foreground">Headings ignore case, spaces, underscores and hyphens. Imports add or update records; blank optional cells preserve saved values. Use Edit to clear a value.</p>
    <label className="exam-field">Student CSV<input type="file" accept=".csv,text/csv" ref={fileInput} disabled={mutation.isPending}
      onChange={(event) => { form.setValue("file", event.target.files?.[0] ?? null, { shouldValidate: true }); mutation.reset(); }} /></label>
    {form.formState.errors.file && <p className="field-error" role="alert">{form.formState.errors.file.message}</p>}
    {mutation.isError && <Alert variant="destructive"><AlertTitle>Import failed</AlertTitle><AlertDescription>{mutation.error.message}</AlertDescription></Alert>}
    <Button type="submit" disabled={mutation.isPending}><Upload size={16} aria-hidden="true" /> {mutation.isPending ? "Importing…" : "Import students"}</Button>
    {mutation.isSuccess && <div role="status" className="scanner-summary"><strong>Import saved · {mutation.data.sourceFilename}</strong>
      <ImportResult result={mutation.data.result} /></div>}
  </form></CardContent></Card>;
}

function ImportResult({ result }: { result: StudentImportResult }) {
  return <div className="space-y-2 pt-2 text-sm"><p>{importCountText(result)}</p>
    {result.updated.map((row) => <p key={`updated-${row.lineNumber}`}>
      Line {row.lineNumber} · {row.rollNumber} · {snapshotText(row.oldValues)} → {snapshotText(row.newValues)}
    </p>)}
    {result.rejected.map((row) => <p className="field-error" key={`rejected-${row.lineNumber}`}>
      Line {row.lineNumber}{row.rollNumber ? ` · ${row.rollNumber}` : ""} · {row.reason}
    </p>)}
  </div>;
}
