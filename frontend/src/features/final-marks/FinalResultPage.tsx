import { useState } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { ArrowLeft, FileCheck2 } from "lucide-react";
import { Link } from "react-router-dom";
import { Alert, AlertDescription, AlertTitle } from "@/components/ui/alert";
import { Button } from "@/components/ui/button";
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from "@/components/ui/card";
import { Skeleton } from "@/components/ui/skeleton";
import { getFinalResult } from "@/features/evaluation/evaluationApi";
import { correctFinalMark, type CorrectionRequest } from "./finalMarksApi";
import { FinalResultContent } from "./FinalResultContent";

export function FinalResultPage({ id, backTo }: { id: string; backTo: "exams" | "read-mark" }) {
  const client = useQueryClient();
  const [message, setMessage] = useState("");
  const resultKey = ["evaluation", "final", id];
  const result = useQuery({ queryKey: resultKey, queryFn: () => getFinalResult(id), staleTime: 0 });
  const correction = useMutation({
    mutationFn: (request: CorrectionRequest) => correctFinalMark(id, request),
    onSuccess: (updated) => {
      client.setQueryData(resultKey, updated);
      setMessage("Correction saved. The total and history have been updated.");
    },
  });

  return <div className="page-stack">
    <section className="page-heading">
      <div className="page-icon"><FileCheck2 size={22} aria-hidden="true" /></div>
      <div><span className="eyebrow">EVALUATION</span><h1>Approved result</h1>
        <p>View finalized marks, corrections and their history.</p></div>
    </section>
    <Button asChild variant="secondary" className="w-fit"><Link to={`/workspace/${backTo}`}>
      <ArrowLeft size={16} aria-hidden="true" /> {backTo === "exams" ? "Exams" : "Read and mark"}
    </Link></Button>
    {message && <p className="text-sm text-emerald-800" role="status">{message}</p>}
    <Card><CardHeader><CardTitle className="break-all">Submission {id}</CardTitle>
      <CardDescription>Corrections require a reason and update the final total.</CardDescription></CardHeader>
      <CardContent>
        {result.isPending ? <Skeleton className="h-32 w-full" aria-label="Loading final result" />
          : result.isError ? <Alert variant="destructive"><AlertTitle>Could not load final result</AlertTitle>
            <AlertDescription>{result.error.message}</AlertDescription>
            <Button className="mt-2" variant="secondary" onClick={() => void result.refetch()}>Try again</Button></Alert>
          : !result.data ? <p className="scanner-empty">Final marks have not been approved.</p>
          : <FinalResultContent result={result.data} showHistory busy={correction.isPending}
            error={correction.isError ? { question: correction.variables.question, message: correction.error.message } : null}
            onCorrect={(question, marks, reason) => {
              setMessage("");
              return correction.mutateAsync({ question, marks, reason });
            }} />}
      </CardContent>
    </Card>
  </div>;
}
