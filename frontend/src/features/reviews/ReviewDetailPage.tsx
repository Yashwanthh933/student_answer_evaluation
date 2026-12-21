import { useState } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { ArrowLeft, FileCheck2 } from "lucide-react";
import { Link } from "react-router-dom";
import { Alert, AlertDescription, AlertTitle } from "@/components/ui/alert";
import { Button } from "@/components/ui/button";
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from "@/components/ui/card";
import { Skeleton } from "@/components/ui/skeleton";
import { FinalResultPanel } from "@/features/evaluation/EvaluationResults";
import { approveReview, getReview, saveReviewMark } from "./reviewApi";
import { ReviewQuestionCard } from "./ReviewQuestionCard";
import { ReviewStatusBadge } from "./ReviewsPage";
import type { ReviewDetail, ReviewMarkRequest } from "./reviewTypes";

export function ReviewDetailPage({ id }: { id: string }) {
  const client = useQueryClient();
  const [confirmApproval, setConfirmApproval] = useState(false);
  const [savedMessage, setSavedMessage] = useState("");
  const detailKey = ["reviews", "detail", id];
  const review = useQuery({ queryKey: detailKey, queryFn: () => getReview(id) });
  const save = useMutation({
    mutationFn: (request: ReviewMarkRequest) => saveReviewMark(id, request),
    onSuccess: (detail) => {
      client.setQueryData(detailKey, detail);
      setSavedMessage("Mark saved. The running total has been updated.");
    },
  });
  const approve = useMutation({
    mutationFn: () => approveReview(id),
    onSuccess: (result) => {
      client.setQueryData(["evaluation", "final", id], result);
      client.setQueryData<ReviewDetail>(detailKey, (previous) =>
        previous ? { ...previous, status: "FINALIZED" } : previous);
      setConfirmApproval(false);
      setSavedMessage("Final marks approved.");
    },
  });

  const saveMark = (question: string, marks: number, reason: string) => {
    setSavedMessage("");
    return save.mutateAsync({ question, marks, reason });
  };

  return <div className="page-stack">
    <section className="page-heading">
      <div className="page-icon"><FileCheck2 size={22} aria-hidden="true" /></div>
      <div><span className="eyebrow">FACULTY WORKSPACE</span><h1>Review script</h1>
        <p>Review the script and its marks, then approve the final result.</p></div>
    </section>
    <Button asChild variant="secondary" className="w-fit"><Link to="/workspace/my-reviews">
      <ArrowLeft size={16} aria-hidden="true" /> My reviews
    </Link></Button>
    {savedMessage && <p className="text-sm text-emerald-800" role="status">{savedMessage}</p>}
    {review.isPending ? <Skeleton className="h-40 w-full" aria-label="Loading review" />
      : review.isError ? <Alert variant="destructive"><AlertTitle>Could not load this review</AlertTitle>
        <AlertDescription>{review.error.message}</AlertDescription>
        <Button className="mt-2" variant="secondary" onClick={() => void review.refetch()}>Try again</Button></Alert>
      : review.data.status === "FINALIZED" ? <FinalResultPanel id={id} initiallyOpen />
      : <>
        <Card><CardHeader>
          <CardTitle className="break-all">Submission {review.data.submissionNumber}</CardTitle>
          <CardDescription><ReviewStatusBadge status={review.data.status} /></CardDescription>
        </CardHeader><CardContent className="space-y-3">
          <p className="text-lg font-semibold">Running total · {review.data.totalAwarded} / {review.data.totalMaximum}</p>
          {review.data.newerAiResultExists && <Alert><AlertTitle>A newer AI result exists</AlertTitle>
            <AlertDescription>This review uses the result captured when it was opened.</AlertDescription></Alert>}
          <div className="flex flex-wrap items-center gap-3">
            {!confirmApproval && <Button onClick={() => { approve.reset(); setConfirmApproval(true); }}
              disabled={save.isPending || approve.isPending}>Approve final marks</Button>}
            {confirmApproval && <div className="space-y-2" role="group" aria-label="Confirm final approval">
              <p className="text-sm">Approve the saved marks as final? You will no longer be able to edit them.</p>
              <div className="flex gap-2">
                <Button disabled={approve.isPending || save.isPending} onClick={() => approve.mutate()}>
                  {approve.isPending ? "Approving…" : "Confirm approval"}</Button>
                <Button variant="secondary" disabled={approve.isPending} onClick={() => setConfirmApproval(false)}>Cancel</Button>
              </div>
            </div>}
          </div>
          {approve.isError && <Alert variant="destructive"><AlertTitle>Approval failed</AlertTitle>
            <AlertDescription>{approve.error.message}</AlertDescription></Alert>}
        </CardContent></Card>
        <Card><CardHeader><CardTitle>Script pages</CardTitle>
          <CardDescription>Expand a page to inspect the original script.</CardDescription></CardHeader>
          <CardContent className="space-y-3">
            {review.data.pages.length === 0 ? <p className="scanner-empty">No pages are available.</p>
              : [...review.data.pages].sort((a, b) => a.pageNumber - b.pageNumber).map((page) =>
                <ReviewPageImage key={page.pageNumber} pageNumber={page.pageNumber} url={page.imageUrl} />)}
          </CardContent>
        </Card>
        <Card><CardHeader><CardTitle>Questions and marks</CardTitle>
          <CardDescription>Save a reason with each mark change.</CardDescription></CardHeader>
          <CardContent className="space-y-4">
            {review.data.questions.length === 0 ? <p className="scanner-empty">This result has no question marks to review.</p>
              : review.data.questions.map((question) => <ReviewQuestionCard key={question.question} question={question}
                busy={save.isPending || approve.isPending || confirmApproval}
                error={save.isError && save.variables.question === question.question ? save.error.message : null}
                onSave={saveMark} />)}
          </CardContent>
        </Card>
      </>}
  </div>;
}

function ReviewPageImage({ pageNumber, url }: { pageNumber: number; url: string }) {
  const [failed, setFailed] = useState(false);
  return <details className="rounded-lg border border-border p-3" open={pageNumber === 1}>
    <summary className="cursor-pointer font-medium">Page {pageNumber}</summary>
    {failed ? <div className="mt-3 text-sm" role="alert">
      <p>Could not load this page image.</p>
      <Button className="mt-2" variant="secondary" onClick={() => setFailed(false)}>Try again</Button>
    </div> : <img className="mt-3 max-h-[70vh] w-full object-contain" src={url}
      alt={`Submission page ${pageNumber}`} loading="lazy" onError={() => setFailed(true)} />}
  </details>;
}
