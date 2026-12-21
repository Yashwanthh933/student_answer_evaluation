import { useState } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { zodResolver } from "@hookform/resolvers/zod";
import { CheckCircle2, ScanLine } from "lucide-react";
import { useForm } from "react-hook-form";
import { Link } from "react-router-dom";
import { z } from "zod";
import { Alert, AlertDescription, AlertTitle } from "@/components/ui/alert";
import { Button } from "@/components/ui/button";
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from "@/components/ui/card";
import { Skeleton } from "@/components/ui/skeleton";
import { checkStudent, confirmStudent, getConfirmation } from "./scannerApi";
import type { StudentDetails } from "@/lib/api/studentTypes";
import type { ConfirmationPage } from "./scannerTypes";

const rollSchema = z.object({
  rollNumber: z.string().trim().min(1, "Enter the roll number on the first page.")
    .refine((value) => value.replace(/\s/g, "").length <= 120, "Roll number must be at most 120 characters."),
});

type RollForm = z.infer<typeof rollSchema>;

export function ConfirmStudentPage({ submissionId }: { submissionId: string }) {
  const queryClient = useQueryClient();
  const page = useQuery({
    queryKey: ["scanner", "confirmation", submissionId],
    queryFn: () => getConfirmation(submissionId),
  });
  const [checkedRoll, setCheckedRoll] = useState<string | null>(null);
  const [ackMismatch, setAckMismatch] = useState(false);
  const [ackDuplicate, setAckDuplicate] = useState(false);
  const [imageFailed, setImageFailed] = useState(false);
  const form = useForm<RollForm>({ resolver: zodResolver(rollSchema), defaultValues: { rollNumber: "" } });

  const check = useMutation({
    mutationFn: (rollNumber: string) => checkStudent(submissionId, rollNumber),
    onSuccess: (_result, rollNumber) => setCheckedRoll(rollNumber),
  });
  const confirm = useMutation({
    mutationFn: () => confirmStudent(submissionId, {
      rollNumber: checkedRoll ?? "",
      confirmBranchYearMismatch: ackMismatch,
      confirmDuplicate: ackDuplicate,
    }),
    onSuccess: (result) => {
      queryClient.setQueryData<ConfirmationPage>(["scanner", "confirmation", submissionId], (previous) => previous ? {
        ...previous, status: result.status, student: result.student,
        branchYearMismatch: result.branchYearMismatch, duplicateForExam: result.duplicateForExam,
      } : previous);
    },
  });

  function runCheck(rollNumber: string) {
    setCheckedRoll(null);
    setAckMismatch(false);
    setAckDuplicate(false);
    confirm.reset();
    check.mutate(rollNumber);
  }

  function clearCheck() {
    setCheckedRoll(null);
    setAckMismatch(false);
    setAckDuplicate(false);
    check.reset();
    confirm.reset();
  }

  const result = check.data;
  const confirmedStudent = confirm.data?.student
    ?? (page.data?.status === "IDENTIFIED" ? page.data.student : null);
  const busy = check.isPending || confirm.isPending;
  const canConfirm = Boolean(result?.found && result.student && checkedRoll)
    && (!result?.branchYearMismatch || ackMismatch)
    && (!result?.duplicateSubmissionId || ackDuplicate);

  return (
    <div className="page-stack">
      <section className="page-heading">
        <div className="page-icon"><ScanLine size={22} aria-hidden="true" /></div>
        <div>
          <span className="eyebrow">SCANNER WORKSPACE</span>
          <h1>Confirm student</h1>
          <p>Check the roll number against the first page and confirm the matching student.</p>
        </div>
      </section>

      {page.isPending ? (
        <div className="space-y-3" role="status" aria-label="Loading submission">
          <Skeleton className="h-12 w-full" /><Skeleton className="h-72 w-full" />
        </div>
      ) : page.isError ? (
        <Alert variant="destructive">
          <AlertTitle>Could not load the submission</AlertTitle>
          <AlertDescription>{page.error.message}</AlertDescription>
          <Button className="mt-3" variant="secondary" onClick={() => void page.refetch()}>Try again</Button>
        </Alert>
      ) : page.data && (
        <>
          <div className="scanner-summary">
            <strong>{page.data.examName}</strong>
            <span>{page.data.examBranch} · Year {page.data.examYear}</span>
            <span className="break-all">Submission {page.data.submissionId}</span>
          </div>
          <div className="scanner-confirm-grid">
            <Card>
              <CardHeader>
                <CardTitle>First page</CardTitle>
                <CardDescription>Use the image to read the student’s roll number.</CardDescription>
              </CardHeader>
              <CardContent>
                {imageFailed ? (
                  <Alert variant="destructive">
                    <AlertTitle>Image could not be displayed</AlertTitle>
                    <AlertDescription>Refresh the page to try loading it again.</AlertDescription>
                    <Button variant="secondary" className="mt-3" onClick={() => setImageFailed(false)}>Try again</Button>
                  </Alert>
                ) : (
                  <img className="scanner-first-page" src={page.data.firstPageImageUrl}
                    alt="First page of the submitted answer script" onError={() => setImageFailed(true)} />
                )}
              </CardContent>
            </Card>

            <Card>
              <CardHeader>
                <CardTitle>{confirmedStudent ? "Student confirmed" : "Check roll number"}</CardTitle>
                <CardDescription>
                  {confirmedStudent ? "The submission is linked to the student." : "Type the roll number shown on the first page."}
                </CardDescription>
              </CardHeader>
              <CardContent className="space-y-4">
                {confirmedStudent ? (
                  <>
                    <div className="scanner-success" role="status"><CheckCircle2 size={18} /> Identified</div>
                    <StudentSummary student={confirmedStudent} />
                    <Button asChild><Link to="/workspace/new-submission">Start another submission</Link></Button>
                    <Link className="scanner-link" to="/workspace/my-submissions">View my submissions</Link>
                  </>
                ) : (
                  <>
                    <form className="space-y-3" onSubmit={form.handleSubmit(({ rollNumber }) => runCheck(rollNumber))}>
                      <label className="scanner-field">Roll number
                        <input type="text" autoComplete="off" maxLength={150} disabled={busy}
                          aria-invalid={Boolean(form.formState.errors.rollNumber)}
                          {...form.register("rollNumber", { onChange: clearCheck })} />
                      </label>
                      {form.formState.errors.rollNumber && (
                        <p role="alert" className="text-sm text-red-700">{form.formState.errors.rollNumber.message}</p>
                      )}
                      <Button type="submit" disabled={busy}>{check.isPending ? "Checking…" : "Check student"}</Button>
                    </form>
                    {check.isError && <Alert variant="destructive"><AlertTitle>Check failed</AlertTitle><AlertDescription>{check.error.message}</AlertDescription></Alert>}
                    {result && (
                      result.found && result.student ? (
                        <div className="space-y-4">
                          <StudentSummary student={result.student} />
                          {result.branchYearMismatch && (
                            <label className="scanner-warning">
                              <input type="checkbox" checked={ackMismatch} disabled={busy}
                                onChange={(event) => setAckMismatch(event.target.checked)} />
                              <span>Confirm anyway. The student’s branch or year differs from the exam.</span>
                            </label>
                          )}
                          {result.duplicateSubmissionId && (
                            <label className="scanner-warning">
                              <input type="checkbox" checked={ackDuplicate} disabled={busy}
                                onChange={(event) => setAckDuplicate(event.target.checked)} />
                              <span>Confirm anyway. This student already has a submission for this exam.</span>
                            </label>
                          )}
                          <Button disabled={!canConfirm || busy} onClick={() => confirm.mutate()}>
                            {confirm.isPending ? "Confirming…" : "Confirm student"}
                          </Button>
                        </div>
                      ) : (
                        <div className="scanner-empty space-y-3" role="status">
                          <p>No exact match. {result.suggestions.length ? "Choose a suggestion or retype the number." : "Try the roll number again."}</p>
                          <div className="flex flex-wrap gap-2">
                            {result.suggestions.map((suggestion) => (
                              <Button key={suggestion} variant="secondary" disabled={busy} onClick={() => {
                                form.setValue("rollNumber", suggestion, { shouldValidate: true });
                                runCheck(suggestion);
                              }}>{suggestion}</Button>
                            ))}
                          </div>
                        </div>
                      )
                    )}
                    {confirm.isError && <Alert variant="destructive"><AlertTitle>Confirmation failed</AlertTitle><AlertDescription>{confirm.error.message}</AlertDescription></Alert>}
                  </>
                )}
              </CardContent>
            </Card>
          </div>
        </>
      )}
    </div>
  );
}

function StudentSummary({ student }: { student: StudentDetails }) {
  const details = [
    ["Roll number", student.rollNumber],
    ["Name", student.name],
    ["Branch", student.branch],
    ["Year", student.yearOfStudy == null ? null : String(student.yearOfStudy)],
    ["Section", student.section],
  ];
  return (
    <div className="scanner-summary">
      <strong>Student details</strong>
      <dl className="scanner-details">
        {details.map(([label, value]) => (
          <div key={label}><dt>{label}</dt><dd>{value || "Not recorded"}</dd></div>
        ))}
      </dl>
    </div>
  );
}
