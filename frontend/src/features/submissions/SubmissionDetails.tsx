import { useState } from "react";
import { useQuery } from "@tanstack/react-query";
import { ExternalLink } from "lucide-react";
import { Alert, AlertDescription, AlertTitle } from "@/components/ui/alert";
import { Button } from "@/components/ui/button";
import { Skeleton } from "@/components/ui/skeleton";
import { getSubmissionPages } from "./submissionApi";
import type { Submission } from "./submissionTypes";
import { displayStatus, processingLabel } from "./submissionWorkflow";
import { StudentLinkEditor } from "./StudentLinkEditor";

export function SubmissionDetails({ item, canCorrect, scanner }: { item: Submission; canCorrect: boolean; scanner: boolean }) {
  const [editorOpened, setEditorOpened] = useState(false);
  const pages = useQuery({
    queryKey: ["submissions", "pages", item.submissionId],
    queryFn: () => getSubmissionPages(item.submissionId),
  });
  const details = [
    ["Submission ID", item.submissionId],
    ["Branch", item.branch],
    ["Year", String(item.year)],
    ["Semester", item.semester == null ? "Unspecified" : String(item.semester)],
    ["Question paper", item.questionPaperName || "No saved paper link"],
    ["Scanner", item.scannerUsername ? `${item.scannerName} (@${item.scannerUsername})` : item.scannerName],
    ["Pages", String(item.pageCount)],
  ];
  if (!scanner) {
    details.push(["Latest evaluator", item.evaluatorProvider
      ? `${item.evaluatorProvider} · ${item.evaluatorModel || "Model unspecified"} · ${item.evaluatorSucceeded ? "Succeeded" : "Failed"}`
      : "Not evaluated"]);
    details.push(["Processing stage", displayStatus(item.processingStage)]);
    details.push(["Latest job", processingLabel(item.processingState, item.processingJobType)]);
  }
  return (
    <div className="submission-expanded space-y-5">
      <dl className="submission-metadata">
        {details.map(([label, value]) => <div key={label}><dt>{label}</dt><dd>{value}</dd></div>)}
      </dl>
      {!scanner && item.processingFailureReason && <Alert variant="destructive">
        <AlertTitle>Latest job details</AlertTitle><AlertDescription>{item.processingFailureReason}</AlertDescription>
      </Alert>}
      <div>
        <h3 className="mb-3 font-semibold">Page images</h3>
        {pages.isPending ? <Skeleton className="h-20 w-full" /> : pages.isError ? (
          <Alert variant="destructive"><AlertTitle>Could not load pages</AlertTitle>
            <AlertDescription>{pages.error.message}</AlertDescription>
            <Button className="mt-2" variant="secondary" onClick={() => void pages.refetch()}>Try again</Button>
          </Alert>
        ) : pages.data.length === 0 ? <p className="text-sm text-muted-foreground">No pages available.</p> : (
          <ol className="submission-images">
            {pages.data.map((page) => <li key={page.pageNumber}>
              <a href={page.imageUrl} target="_blank" rel="noreferrer" className="submission-image-link">
                <img src={page.imageUrl} loading="lazy" alt={`Answer script page ${page.pageNumber}`} />
                <span>Page {page.pageNumber} <ExternalLink size={13} aria-hidden="true" /></span>
              </a>
            </li>)}
          </ol>
        )}
      </div>
      {canCorrect && <details className="submission-correction" onToggle={(event) => {
        if (event.currentTarget.open) setEditorOpened(true);
      }}>
        <summary>Correct student link</summary>
        {editorOpened && <div className="mt-4"><StudentLinkEditor submissionId={item.submissionId} /></div>}
      </details>}
    </div>
  );
}
