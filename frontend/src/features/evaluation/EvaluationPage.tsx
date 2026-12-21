import { useState } from "react";
import { useQuery } from "@tanstack/react-query";
import { FileCheck2 } from "lucide-react";
import { useSearchParams } from "react-router-dom";
import { Alert, AlertDescription, AlertTitle } from "@/components/ui/alert";
import { Button } from "@/components/ui/button";
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from "@/components/ui/card";
import { Skeleton } from "@/components/ui/skeleton";
import { getEvaluationCapabilities, getEvaluationSubmissions } from "./evaluationApi";
import { EvaluationDetail } from "./EvaluationDetail";

export function EvaluationPage({ readOnly }: { readOnly: boolean }) {
  const [params, setParams] = useSearchParams();
  const [search, setSearch] = useState("");
  const selected = params.get("submission") ?? "";
  const submissions = useQuery({ queryKey: ["evaluation", "submissions"], queryFn: getEvaluationSubmissions });
  const capabilities = useQuery({
    queryKey: ["evaluation", "capabilities"], queryFn: getEvaluationCapabilities, enabled: !readOnly,
  });
  const matches = submissions.data?.filter((item) => item.submissionId.toLowerCase().includes(search.trim().toLowerCase())) ?? [];
  const exists = submissions.data?.some((item) => item.submissionId === selected);
  const canRun = !readOnly && capabilities.data?.canRun === true;

  return <div className="page-stack">
    <section className="page-heading"><div className="page-icon"><FileCheck2 size={22} aria-hidden="true" /></div>
      <div><span className="eyebrow">EVALUATION</span><h1>{readOnly ? "Saved results" : "Read and mark"}</h1>
        <p>{readOnly ? "Inspect saved readings and marking results." : "Select a script to read its pages and mark answers."}</p></div>
    </section>
    <Card><CardHeader><CardTitle>Select a submission</CardTitle>
      <CardDescription>Find a script by its submission ID.</CardDescription></CardHeader>
      <CardContent className="space-y-4">
        {submissions.isPending ? <Skeleton className="h-20 w-full" /> : submissions.isError ? (
          <Alert variant="destructive"><AlertTitle>Could not load submissions</AlertTitle><AlertDescription>{submissions.error.message}</AlertDescription>
            <Button variant="secondary" onClick={() => void submissions.refetch()}>Try again</Button></Alert>
        ) : !submissions.data.length ? <p className="scanner-empty">No submissions have been saved yet.</p> : <>
          <label className="exam-field">Search submission ID<input type="search" value={search} onChange={(event) => setSearch(event.target.value)} /></label>
          <label className="exam-field">Submission<select value={selected} onChange={(event) => {
            setParams(event.target.value ? { submission: event.target.value } : {});
          }}>
            <option value="">Choose a submission</option>
            {selected && exists && !matches.some((item) => item.submissionId === selected) &&
              <option value={selected}>Selected · {selected}</option>}
            {matches.map((item) => <option key={item.submissionId} value={item.submissionId}>
              {item.submissionId} · {item.pageCount} {item.pageCount === 1 ? "page" : "pages"}</option>)}
          </select></label>
          {!matches.length && <p className="scanner-empty">No submissions match this search.</p>}
          {selected && !exists && <p className="field-error">This submission is not in the available list.</p>}
        </>}
        {!readOnly && capabilities.isError && <Alert variant="destructive"><AlertTitle>Could not check available actions</AlertTitle>
          <AlertDescription>{capabilities.error.message}</AlertDescription></Alert>}
      </CardContent>
    </Card>
    {exists && <EvaluationDetail key={selected} id={selected} canRun={canRun} />}
  </div>;
}
