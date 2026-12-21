import { useState } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { ListChecks } from "lucide-react";
import { useForm } from "react-hook-form";
import { useSearchParams } from "react-router-dom";
import { Alert, AlertDescription, AlertTitle } from "@/components/ui/alert";
import { Button } from "@/components/ui/button";
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from "@/components/ui/card";
import { Skeleton } from "@/components/ui/skeleton";
import { getRubric, getRubricExams, saveRubric } from "./rubricApi";
import type { Rubric } from "./rubricTypes";

export function RubricsPage() {
  const [params, setParams] = useSearchParams();
  const [dirty, setDirty] = useState(false);
  const [pending, setPending] = useState<string | null>(null);
  const exams = useQuery({ queryKey: ["rubrics", "exams"], queryFn: getRubricExams });
  const selected = exams.data?.some((exam) => exam.id === params.get("exam"))
    ? params.get("exam") ?? "" : exams.data?.[0]?.id ?? "";
  const rubric = useQuery({ queryKey: ["rubrics", "exam", selected], queryFn: () => getRubric(selected), enabled: Boolean(selected) });

  function select(id: string) {
    setDirty(false);
    setPending(null);
    setParams({ exam: id });
  }

  return <div className="page-stack">
    <section className="page-heading"><div className="page-icon"><ListChecks size={22} aria-hidden="true" /></div>
      <div><span className="eyebrow">EVALUATION</span><h1>Exam rubrics</h1>
        <p>Write and save the marking criteria for each examination.</p></div>
    </section>
    <Card><CardHeader><CardTitle>Rubric editor</CardTitle><CardDescription>Choose an exam to view or update its rubric.</CardDescription></CardHeader>
      <CardContent className="space-y-4">
        {exams.isPending ? <Skeleton className="h-16 w-full" /> : exams.isError ? (
          <Alert variant="destructive"><AlertTitle>Could not load exams</AlertTitle><AlertDescription>{exams.error.message}</AlertDescription>
            <Button className="mt-2" variant="secondary" onClick={() => void exams.refetch()}>Try again</Button></Alert>
        ) : !exams.data.length ? <p className="scanner-empty">No exams have been created yet.</p> : <>
          <label className="exam-field">Exam<select value={selected} onChange={(event) => dirty ? setPending(event.target.value) : select(event.target.value)}>
            {exams.data.map((exam) => <option key={exam.id} value={exam.id}>{exam.name} · {exam.subjectName} · {exam.branch} · Year {exam.year}</option>)}
          </select></label>
          {pending && <div className="scanner-warning"><div><strong>Unsaved changes</strong><p>Discard your edits to switch exams?</p>
            <div className="mt-2 flex gap-2"><Button size="sm" onClick={() => select(pending)}>Discard and switch</Button>
              <Button size="sm" variant="secondary" onClick={() => setPending(null)}>Keep editing</Button></div></div></div>}
          {rubric.isPending ? <Skeleton className="h-32 w-full" /> : rubric.isError ? (
            <Alert variant="destructive"><AlertTitle>Could not load rubric</AlertTitle><AlertDescription>{rubric.error.message}</AlertDescription>
              <Button className="mt-2" variant="secondary" onClick={() => void rubric.refetch()}>Try again</Button></Alert>
          ) : <RubricEditor key={selected} examId={selected} rubric={rubric.data} onDirty={setDirty} />}
        </>}
      </CardContent>
    </Card>
  </div>;
}

function RubricEditor({ examId, rubric, onDirty }: { examId: string; rubric: Rubric; onDirty: (dirty: boolean) => void }) {
  const client = useQueryClient();
  const form = useForm<{ rubricText: string }>({ defaultValues: { rubricText: rubric.rubricText } });
  const save = useMutation({
    mutationFn: ({ rubricText }: { rubricText: string }) => saveRubric(examId, rubricText),
    onSuccess: (result) => {
      client.setQueryData(["rubrics", "exam", examId], result);
      form.reset({ rubricText: result.rubricText });
      onDirty(false);
      void client.invalidateQueries({ queryKey: ["exams", "list"] });
    },
  });
  const field = form.register("rubricText");
  return <>
    <form className="space-y-3" onSubmit={form.handleSubmit((values) => save.mutate(values))}>
      <label className="exam-field">Rubric text<textarea rows={12} spellCheck={false} defaultValue={rubric.rubricText} {...field} onChange={(event) => {
        void field.onChange(event); onDirty(true);
      }} /></label>
      <Button type="submit" disabled={save.isPending}>{save.isPending ? "Saving…" : "Save rubric"}</Button>
      {save.isError && <Alert variant="destructive"><AlertTitle>Could not save rubric</AlertTitle><AlertDescription>{save.error.message}</AlertDescription></Alert>}
      {save.isSuccess && <p role="status" className="scanner-success">Rubric saved.</p>}
    </form>
    <div className="scanner-summary"><strong>{rubric.saved ? "Saved rubric" : "No saved rubric yet"}</strong>
      {rubric.updatedAt && <span>Updated {new Date(rubric.updatedAt).toLocaleString()}</span>}
      <span>Questions covered · {rubric.questionNumbers.join(", ") || "None"}</span>
    </div>
    {rubric.warnings.length > 0 && <Alert><AlertTitle>Saved rubric warnings</AlertTitle>
      <ul className="mt-1 list-inside list-disc text-sm">{rubric.warnings.map((warning, index) => <li key={index}>{warning}</li>)}</ul></Alert>}
  </>;
}
