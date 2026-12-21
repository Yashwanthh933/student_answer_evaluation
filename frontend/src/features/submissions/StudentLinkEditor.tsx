import { useState } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { zodResolver } from "@hookform/resolvers/zod";
import { useForm } from "react-hook-form";
import { z } from "zod";
import { Alert, AlertDescription, AlertTitle } from "@/components/ui/alert";
import { Button } from "@/components/ui/button";
import { Skeleton } from "@/components/ui/skeleton";
import { checkStudentLink, correctStudentLink, getStudentLink } from "./submissionApi";
import type { StudentSummary } from "./submissionTypes";

const schema = z.object({
  rollNumber: z.string().trim().min(1, "Enter a roll number.")
    .refine((value) => value.replace(/\s/g, "").length <= 120, "Use at most 120 characters."),
});
type FormValues = z.infer<typeof schema>;

function studentLabel(student: StudentSummary): string {
  return [student.rollNumber, student.name || "Name not recorded", student.branch,
    student.yearOfStudy == null ? "Year not recorded" : `Year ${student.yearOfStudy}`,
    student.section ? `Section ${student.section}` : "Section not recorded"].join(" · ");
}

export function StudentLinkEditor({ submissionId }: { submissionId: string }) {
  const client = useQueryClient();
  const details = useQuery({
    queryKey: ["submissions", "student-link", submissionId],
    queryFn: () => getStudentLink(submissionId),
  });
  const form = useForm<FormValues>({ resolver: zodResolver(schema), defaultValues: { rollNumber: "" } });
  const [checkedRoll, setCheckedRoll] = useState<string | null>(null);
  const [mismatch, setMismatch] = useState(false);
  const [duplicate, setDuplicate] = useState(false);
  const [saved, setSaved] = useState(false);
  const check = useMutation({
    mutationFn: (roll: string) => checkStudentLink(submissionId, roll),
    onSuccess: (_result, roll) => setCheckedRoll(roll),
  });
  const save = useMutation({
    mutationFn: () => correctStudentLink(submissionId, {
      rollNumber: checkedRoll ?? "", confirmBranchYearMismatch: mismatch, confirmDuplicate: duplicate,
    }),
    onSuccess: () => {
      setSaved(true);
      setCheckedRoll(null);
      setMismatch(false);
      setDuplicate(false);
      form.reset();
      check.reset();
      void client.invalidateQueries({ queryKey: ["submissions"] });
    },
  });

  function clearCheck() {
    setCheckedRoll(null);
    setMismatch(false);
    setDuplicate(false);
    setSaved(false);
    check.reset();
    save.reset();
  }

  function runCheck(roll: string) {
    clearCheck();
    check.mutate(roll);
  }

  const result = check.data;
  const busy = check.isPending || save.isPending;
  const canSave = Boolean(checkedRoll && result?.found && result.student
    && result.student.id !== details.data?.student?.id)
    && (!result?.branchYearMismatch || mismatch) && (!result?.duplicateSubmissionId || duplicate);

  if (details.isPending) return <Skeleton className="h-16 w-full" />;
  if (details.isError) return <Alert variant="destructive"><AlertTitle>Could not load student link</AlertTitle>
    <AlertDescription>{details.error.message}</AlertDescription>
    <Button className="mt-2" variant="secondary" onClick={() => void details.refetch()}>Try again</Button></Alert>;
  return (
    <div className="space-y-4">
      <div>
        <h3 className="font-semibold">Student link</h3>
        <p className="text-sm text-muted-foreground">
          {details.data.student ? studentLabel(details.data.student) : "No student linked. The scanner can confirm this submission."}
        </p>
      </div>
      <div>
        <h4 className="text-sm font-semibold">Link change history</h4>
        {details.data.history.length ? (
          <ul className="mt-2 space-y-2 text-sm text-muted-foreground">
            {details.data.history.map((entry, index) => <li key={`${entry.changedAt}-${index}`}>
              {studentLabel(entry.oldStudent)} → {studentLabel(entry.newStudent)} · {entry.changedBy} · {new Date(entry.changedAt).toLocaleString()}
            </li>)}
          </ul>
        ) : <p className="text-sm text-muted-foreground">No corrections recorded.</p>}
      </div>
      {saved && <p role="status" className="text-sm font-semibold text-emerald-800">Student link saved.</p>}
      {details.data.student && <>
        <form className="space-y-3" onSubmit={form.handleSubmit(({ rollNumber }) => runCheck(rollNumber))}>
          <label className="scanner-field">New roll number
            <input type="text" maxLength={150} disabled={busy} {...form.register("rollNumber", { onChange: clearCheck })} />
          </label>
          {form.formState.errors.rollNumber && <p role="alert" className="text-sm text-red-700">{form.formState.errors.rollNumber.message}</p>}
          <Button type="submit" variant="secondary" disabled={busy}>{check.isPending ? "Checking…" : "Check student"}</Button>
        </form>
        {check.isError && <Alert variant="destructive"><AlertTitle>Check failed</AlertTitle><AlertDescription>{check.error.message}</AlertDescription></Alert>}
        {result && (result.found && result.student ? (
          <div className="space-y-3">
            <p className="text-sm">{studentLabel(result.student)}</p>
            {result.branchYearMismatch && <label className="scanner-warning"><input type="checkbox" checked={mismatch}
              onChange={(event) => setMismatch(event.target.checked)} /> Confirm the branch or year mismatch.</label>}
            {result.duplicateSubmissionId && <label className="scanner-warning"><input type="checkbox" checked={duplicate}
              onChange={(event) => setDuplicate(event.target.checked)} /> Confirm the duplicate submission.</label>}
            {result.student.id === details.data.student.id && <p className="text-sm text-muted-foreground">This student is already linked.</p>}
            <Button disabled={!canSave || busy} onClick={() => save.mutate()}>{save.isPending ? "Saving…" : "Save student link"}</Button>
          </div>
        ) : (
          <div className="scanner-empty space-y-2" role="status">
            <p>No exact match. {result.suggestions.length ? "Choose a suggestion." : "Check the roll number."}</p>
            <div className="flex flex-wrap gap-2">{result.suggestions.map((suggestion) =>
              <Button key={suggestion} variant="secondary" disabled={busy} onClick={() => {
                form.setValue("rollNumber", suggestion);
                runCheck(suggestion);
              }}>{suggestion}</Button>)}</div>
          </div>
        ))}
        {save.isError && <Alert variant="destructive"><AlertTitle>Correction failed</AlertTitle><AlertDescription>{save.error.message}</AlertDescription></Alert>}
      </>}
    </div>
  );
}
