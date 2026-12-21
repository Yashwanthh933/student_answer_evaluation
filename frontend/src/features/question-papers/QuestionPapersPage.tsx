import { useEffect, useRef } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { zodResolver } from "@hookform/resolvers/zod";
import { FileText, Upload } from "lucide-react";
import { useForm } from "react-hook-form";
import { useSearchParams } from "react-router-dom";
import { z } from "zod";
import { Alert, AlertDescription, AlertTitle } from "@/components/ui/alert";
import { Button } from "@/components/ui/button";
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from "@/components/ui/card";
import { Skeleton } from "@/components/ui/skeleton";
import { getPaperExams, getPaperState, uploadPaper } from "./paperApi";
import { isAssignableExam, paperFileError } from "./paperWorkflow";

const schema = z.object({
  file: z.custom<File | null>().superRefine((file, context) => {
    const error = paperFileError(file);
    if (error) context.addIssue({ code: "custom", message: error });
  }),
});
type PaperForm = z.infer<typeof schema>;

export function QuestionPapersPage() {
  const client = useQueryClient();
  const fileInput = useRef<HTMLInputElement>(null);
  const [params, setParams] = useSearchParams();
  const requested = params.get("exam") ?? "";
  const exams = useQuery({ queryKey: ["exams", "paper-list"], queryFn: getPaperExams });
  const available = (exams.data ?? []).filter((exam) => isAssignableExam(exam.name));
  const selected = available.some((exam) => exam.id === requested) ? requested : "";
  const state = useQuery({
    queryKey: ["exams", "paper-state", selected], queryFn: () => getPaperState(selected), enabled: Boolean(selected),
  });
  const form = useForm<PaperForm>({ resolver: zodResolver(schema), defaultValues: { file: null } });
  const upload = useMutation({
    mutationFn: ({ examId, file }: { examId: string; file: File | null }) => {
      if (!file) throw new Error("Choose a PDF.");
      return uploadPaper(examId, file);
    },
    onSuccess: (_receipt, { examId }) => {
      form.reset({ file: null });
      if (fileInput.current) fileInput.current.value = "";
      void client.invalidateQueries({ queryKey: ["exams", "paper-state", examId] });
      void client.invalidateQueries({ queryKey: ["exams", "paper-list"] });
    },
  });

  const resetForm = form.reset;
  const resetUpload = upload.reset;
  useEffect(() => {
    resetForm({ file: null });
    resetUpload();
    if (fileInput.current) fileInput.current.value = "";
  }, [selected, resetForm, resetUpload]);

  function selectExam(id: string) {
    setParams(id ? { exam: id } : {});
  }

  return (
    <div className="page-stack">
      <section className="page-heading">
        <div className="page-icon"><FileText size={22} aria-hidden="true" /></div>
        <div><span className="eyebrow">EXAM MANAGEMENT</span><h1>Question papers</h1>
          <p>Upload a PDF to an exam and review its current and replaced paper records.</p></div>
      </section>
      <Card>
        <CardHeader><CardTitle>Upload question paper</CardTitle>
          <CardDescription>One PDF up to 15 MB. A new upload becomes the current paper.</CardDescription></CardHeader>
        <CardContent>
          {exams.isPending ? <Skeleton className="h-20 w-full" /> : exams.isError ? (
            <Alert variant="destructive"><AlertTitle>Could not load exams</AlertTitle><AlertDescription>{exams.error.message}</AlertDescription>
              <Button className="mt-2" variant="secondary" onClick={() => void exams.refetch()}>Try again</Button></Alert>
          ) : !available.length ? <p className="scanner-empty">Create an exam before uploading a question paper.</p> : (
            <form className="space-y-4" onSubmit={form.handleSubmit((values) => upload.mutate({ ...values, examId: selected }))}>
              <label className="exam-field">Exam
                <select value={selected} disabled={upload.isPending} onChange={(event) => selectExam(event.target.value)}>
                  <option value="">Choose an exam</option>
                  {available.map((exam) => <option key={exam.id} value={exam.id}>
                    {exam.name} · {exam.subjectName} · {exam.branch} · Year {exam.year} · {exam.status}
                  </option>)}
                </select>
              </label>
              {state.isError && <Alert variant="destructive"><AlertTitle>Could not load paper history</AlertTitle>
                <AlertDescription>{state.error.message}</AlertDescription>
                <Button className="mt-2" variant="secondary" onClick={() => void state.refetch()}>Try again</Button></Alert>}
              {state.data?.current && <p className="scanner-empty">Current paper · {state.data.current.displayFilename}. Uploading replaces it.</p>}
              <label className="exam-field">Question paper PDF
                <input ref={fileInput} type="file" accept="application/pdf,.pdf" disabled={!selected || upload.isPending}
                  onChange={(event) => {
                    form.setValue("file", event.target.files?.[0] ?? null, { shouldValidate: true });
                    upload.reset();
                  }} />
              </label>
              {form.formState.errors.file && <p className="field-error" role="alert">{form.formState.errors.file.message}</p>}
              {!selected && <p className="text-sm text-muted-foreground">Choose an exam to enable upload.</p>}
              {upload.isError && <Alert variant="destructive"><AlertTitle>Upload failed</AlertTitle><AlertDescription>{upload.error.message}</AlertDescription></Alert>}
              {upload.isSuccess && <p role="status" className="text-sm font-semibold text-emerald-800">Question paper uploaded.</p>}
              <Button type="submit" disabled={!selected || upload.isPending}>
                <Upload size={16} aria-hidden="true" /> {upload.isPending ? "Uploading…" : "Upload PDF"}
              </Button>
            </form>
          )}
        </CardContent>
      </Card>
      {selected && <Card><CardHeader><CardTitle>Paper history</CardTitle></CardHeader><CardContent>
        {state.isPending ? <Skeleton className="h-16 w-full" /> : state.isError ? <p className="field-error">{state.error.message}</p>
          : !state.data?.history.length ? <p className="scanner-empty">No paper has been uploaded for this exam.</p> : (
            <ul className="space-y-2">{state.data.history.map((paper) => <li key={paper.id} className="paper-history-row">
              <span><strong>{paper.displayFilename}</strong><small>{new Date(paper.uploadedAt).toLocaleString()}</small></span>
              <span className={paper.replaced ? "paper-replaced" : "paper-current"}>{paper.replaced ? "Replaced" : "Current"}</span>
            </li>)}</ul>
          )}
      </CardContent></Card>}
    </div>
  );
}
