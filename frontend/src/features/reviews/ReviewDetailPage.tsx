import { useState } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { ArrowLeft, FileCheck2 } from "lucide-react";
import { Link, useNavigate } from "react-router-dom";
import { Alert, AlertDescription, AlertTitle } from "@/components/ui/alert";
import { Button } from "@/components/ui/button";
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from "@/components/ui/card";
import { Skeleton } from "@/components/ui/skeleton";
import { FinalResultPanel } from "@/features/evaluation/EvaluationResults";
import { getReview, submitReviewMarks } from "./reviewApi";
import { ReviewStatusBadge } from "./ReviewsPage";
import { batchMarks, liveReviewTotal, markInputError, hasOutOfRangeMark } from "./reviewWorkflow";
import type { ReviewMarkInput } from "./reviewTypes";

export function ReviewDetailPage({ id }: { id: string }) {
  const client = useQueryClient();
  const navigate = useNavigate();
  const [draftMarks, setDraftMarks] = useState<Record<string, string>>({});
  const [confirmSubmit, setConfirmSubmit] = useState(false);
  const detailKey = ["reviews", "detail", id];
  const review = useQuery({ queryKey: detailKey, queryFn: () => getReview(id) });
  const save = useMutation({
    mutationFn: (marks: ReviewMarkInput[]) => submitReviewMarks(id, marks),
    onSuccess: (result) => {
      client.setQueryData(["evaluation", "final", id], result);
      void client.invalidateQueries({ queryKey: ["reviews", "list"] });
      navigate("/workspace/my-reviews", { replace: true });
    },
  });

  const totalAwarded = review.data ? liveReviewTotal(review.data, draftMarks) : 0;

  const openConfirmation = () => {
    if (!review.data || hasOutOfRangeMark(review.data.questions, draftMarks)) {
      const firstInvalid = review.data?.questions.find((question) => {
        const value = draftMarks[question.question];
        return value !== undefined && value.trim() !== ""
          && markInputError(value, question.maximumMarks) !== null;
      });
      if (firstInvalid) document.getElementById(markInputId(firstInvalid.question))?.focus();
      return;
    }
    save.reset();
    setConfirmSubmit(true);
  };

  const submit = () => {
    if (!review.data) return;
    save.mutate(batchMarks(review.data.questions, draftMarks));
  };

  return <div className="page-stack">
    <section className="page-heading">
      <div className="page-icon"><FileCheck2 size={22} aria-hidden="true" /></div>
      <div><span className="eyebrow">FACULTY WORKSPACE</span><h1>Review script</h1>
        <p>Inspect each page, enter the final marks, and submit the complete review.</p></div>
    </section>
    <Button asChild variant="secondary" className="w-fit"><Link to="/workspace/my-reviews">
      <ArrowLeft size={16} aria-hidden="true" /> My reviews
    </Link></Button>

    {review.isPending ? <Skeleton className="h-40 w-full" aria-label="Loading review" />
      : review.isError ? <Alert variant="destructive"><AlertTitle>Could not load this review</AlertTitle>
        <AlertDescription>{review.error.message}</AlertDescription>
        <Button className="mt-2" variant="secondary" onClick={() => void review.refetch()}>Try again</Button></Alert>
      : review.data.status === "FINALIZED" ? <FinalResultPanel id={id} initiallyOpen />
      : <>
        <Card>
          <CardContent className="flex flex-wrap items-center justify-between gap-4 pt-6">
            <div>
              <p className="text-sm text-muted-foreground">Submission {review.data.submissionNumber}</p>
              <div className="mt-1 flex flex-wrap items-center gap-3">
                <div aria-live="polite">
                  <p className="text-xs font-semibold uppercase tracking-wide text-muted-foreground">Live total</p>
                  <p className="text-xl font-bold">{formatMarks(totalAwarded)} / {formatMarks(review.data.totalMaximum)}</p>
                </div>
                <ReviewStatusBadge status={review.data.status} />
              </div>
            </div>
            <Button onClick={openConfirmation} disabled={save.isPending || review.data.questions.length === 0}>
              Submit Final Marks
            </Button>
          </CardContent>
          {(!review.data.choiceRulesApplied || review.data.newerAiResultExists || (save.isError && !confirmSubmit)) &&
            <CardContent className="space-y-2 pt-0">
              {!review.data.choiceRulesApplied && <Alert>
                <AlertTitle>No choice rule was applied</AlertTitle>
                <AlertDescription>The total uses a simple sum.</AlertDescription>
              </Alert>}
              {review.data.newerAiResultExists && <Alert>
                <AlertTitle>A newer AI result exists</AlertTitle>
                <AlertDescription>This review uses the result captured when it was opened.</AlertDescription>
              </Alert>}
              {save.isError && !confirmSubmit && <Alert variant="destructive">
                <AlertTitle>Could not submit final marks</AlertTitle>
                <AlertDescription>{save.error.message}</AlertDescription>
              </Alert>}
            </CardContent>}
        </Card>

        <div className="review-workspace-grid">
          <Card className="min-w-0">
            <CardHeader><CardTitle>Script pages</CardTitle>
              <CardDescription>Scroll through the submitted pages while you review the marks.</CardDescription></CardHeader>
            <CardContent>
              {review.data.pages.length === 0 ? <p className="scanner-empty">No pages are available.</p>
                : <div className="review-script-scroll">
                  {[...review.data.pages].sort((a, b) => a.pageNumber - b.pageNumber).map((page) =>
                    <ReviewPageImage key={page.pageNumber} pageNumber={page.pageNumber} url={page.imageUrl} />)}
                </div>}
            </CardContent>
          </Card>

          <aside className="review-marking-sticky" aria-label="Final marks">
            <Card>
              <CardHeader><CardTitle>Final marks</CardTitle>
                <CardDescription>Enter a mark for every rubric question. Blank values submit as 0.</CardDescription></CardHeader>
              <CardContent className="space-y-3">
                {review.data.questions.length === 0 ? <p className="scanner-empty">No rubric questions are available.</p>
                  : review.data.questions.map((question) => {
                    const value = draftMarks[question.question] ?? String(question.currentMarks);
                    const error = markInputError(draftMarks[question.question], question.maximumMarks);
                    const inputId = markInputId(question.question);
                    return <section key={question.question} className="review-mark-row">
                      <div className="flex items-start justify-between gap-3">
                        <div>
                          <h3 className="font-semibold">{question.question}</h3>
                          <p className="text-xs text-muted-foreground">Max {formatMarks(question.maximumMarks)}</p>
                        </div>
                        <p className="shrink-0 text-sm text-muted-foreground">
                          AI {formatMarks(question.aiMarks)} / {formatMarks(question.maximumMarks)}
                        </p>
                      </div>
                      <label className="exam-field" htmlFor={inputId}>Marks
                        <input id={inputId} type="number" min="0" max={question.maximumMarks} step="0.25"
                          value={value} aria-invalid={Boolean(error)} aria-describedby={error ? `${inputId}-error` : undefined}
                          disabled={save.isPending}
                          onChange={(event) => setDraftMarks((current) => ({
                            ...current, [question.question]: event.target.value,
                          }))} />
                      </label>
                      {error && <p id={`${inputId}-error`} className="text-sm text-destructive" role="alert">{error}</p>}
                    </section>;
                  })}
              </CardContent>
            </Card>
          </aside>
        </div>
      </>}

    {confirmSubmit && review.data && <div className="review-confirm-backdrop">
      <div className="review-confirm-dialog" role="alertdialog" aria-modal="true"
        aria-labelledby="review-confirm-title" aria-describedby="review-confirm-description">
        <h2 id="review-confirm-title" className="text-lg font-semibold">Submit final marks?</h2>
        <p id="review-confirm-description" className="mt-2 text-sm text-muted-foreground">
          This will finalize the marks and prevent further Faculty edits.
        </p>
        <p className="mt-4 text-lg font-bold">Final total · {formatMarks(totalAwarded)} / {formatMarks(review.data.totalMaximum)}</p>
        {save.isError && <Alert variant="destructive" className="mt-3">
          <AlertTitle>Submission failed</AlertTitle>
          <AlertDescription>{save.error.message}</AlertDescription>
        </Alert>}
        <div className="mt-5 flex justify-end gap-2">
          <Button variant="secondary" disabled={save.isPending} onClick={() => setConfirmSubmit(false)}>Cancel</Button>
          <Button disabled={save.isPending} onClick={submit}>
            {save.isPending ? "Submitting…" : "Confirm submission"}
          </Button>
        </div>
      </div>
    </div>}
  </div>;
}

function ReviewPageImage({ pageNumber, url }: { pageNumber: number; url: string }) {
  const [failed, setFailed] = useState(false);
  return <article className="review-script-page">
    <h3 className="text-sm font-semibold">Page {pageNumber}</h3>
    {failed ? <div className="mt-3 text-sm" role="alert">
      <p>Could not load this page image.</p>
      <Button className="mt-2" variant="secondary" onClick={() => setFailed(false)}>Try again</Button>
    </div> : <img className="mt-3 max-h-[72vh] w-full object-contain" src={url}
      alt={`Submission page ${pageNumber}`} loading="lazy" onError={() => setFailed(true)} />}
  </article>;
}

function markInputId(question: string): string {
  return `review-mark-${question.replace(/[^a-zA-Z0-9_-]/g, "-")}`;
}

function formatMarks(value: number): string {
  return Number(value.toFixed(2)).toString();
}
