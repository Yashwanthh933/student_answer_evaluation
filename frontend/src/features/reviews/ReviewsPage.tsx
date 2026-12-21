import { useState } from "react";
import { useQuery } from "@tanstack/react-query";
import { ClipboardList } from "lucide-react";
import { Link } from "react-router-dom";
import { Alert, AlertDescription, AlertTitle } from "@/components/ui/alert";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from "@/components/ui/card";
import { Skeleton } from "@/components/ui/skeleton";
import { getReviews } from "./reviewApi";
import type { ReviewStatus } from "./reviewTypes";

const statusLabels: Record<ReviewStatus, string> = {
  ASSIGNED: "Assigned",
  IN_REVIEW: "In review",
  FINALIZED: "Finalized",
};

export function ReviewStatusBadge({ status }: { status: ReviewStatus }) {
  const color = status === "FINALIZED" ? "bg-emerald-100 text-emerald-900 border-emerald-200"
    : status === "IN_REVIEW" ? "bg-amber-100 text-amber-900 border-amber-200" : "";
  return <Badge className={color}>{statusLabels[status]}</Badge>;
}

export function ReviewsPage() {
  const [page, setPage] = useState(0);
  const reviews = useQuery({
    queryKey: ["reviews", "list", page],
    queryFn: () => getReviews(page),
    staleTime: 0,
  });

  return <div className="page-stack">
    <section className="page-heading">
      <div className="page-icon"><ClipboardList size={22} aria-hidden="true" /></div>
      <div><span className="eyebrow">FACULTY WORKSPACE</span><h1>My reviews</h1>
        <p>Open an assigned script to review its marks or view its final result.</p></div>
    </section>
    <Card>
      <CardHeader><CardTitle>Assigned scripts</CardTitle>
        <CardDescription>Review status is updated as you open and approve scripts.</CardDescription></CardHeader>
      <CardContent className="space-y-4">
        {reviews.isPending ? <Skeleton className="h-32 w-full" aria-label="Loading assigned scripts" />
          : reviews.isError ? <Alert variant="destructive"><AlertTitle>Could not load assigned scripts</AlertTitle>
            <AlertDescription>{reviews.error.message}</AlertDescription>
            <Button className="mt-2" variant="secondary" onClick={() => void reviews.refetch()}>Try again</Button></Alert>
          : reviews.data.totalItems === 0 ? <div className="scanner-empty">
            <p>No scripts have been assigned to you yet.</p>
            <Button className="mt-2" variant="secondary" onClick={() => void reviews.refetch()}>Refresh</Button>
          </div> : <>
            <p className="text-sm text-muted-foreground">{reviews.data.totalItems} assigned scripts</p>
            <div className="submission-table-wrap"><table className="submission-table">
              <thead><tr><th>Submission</th><th>Exam</th><th>Subject</th><th>Status</th><th>Action</th></tr></thead>
              <tbody>{reviews.data.items.map((item) => <tr key={item.submissionNumber}>
                <td className="break-all">{item.submissionNumber}</td><td>{item.examName}</td><td>{item.subjectName}</td>
                <td><ReviewStatusBadge status={item.status} /></td>
                <td><Button asChild variant="secondary"><Link to={`/workspace/my-reviews/${encodeURIComponent(item.submissionNumber)}`}>
                  {item.status === "FINALIZED" ? "View result" : "Open review"}
                </Link></Button></td>
              </tr>)}</tbody>
            </table></div>
            {reviews.data.totalPages > 1 && <nav className="flex items-center gap-3" aria-label="Review pages">
              <Button variant="secondary" disabled={page === 0} onClick={() => setPage((value) => value - 1)}>Previous</Button>
              <span className="text-sm">Page {reviews.data.page + 1} of {reviews.data.totalPages}</span>
              <Button variant="secondary" disabled={page + 1 >= reviews.data.totalPages}
                onClick={() => setPage((value) => value + 1)}>Next</Button>
            </nav>}
          </>}
      </CardContent>
    </Card>
  </div>;
}
