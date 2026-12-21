import { useQuery } from "@tanstack/react-query";
import { ClipboardList, Plus } from "lucide-react";
import { Link, useSearchParams } from "react-router-dom";
import { Alert, AlertDescription, AlertTitle } from "@/components/ui/alert";
import { Button } from "@/components/ui/button";
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from "@/components/ui/card";
import { Skeleton } from "@/components/ui/skeleton";
import { getSubmissionFilters, getSubmissions } from "./submissionApi";
import { SubmissionFiltersForm } from "./SubmissionFiltersForm";
import { SubmissionTable } from "./SubmissionTable";
import { EMPTY_SUBMISSION_FILTERS, readSubmissionFilters, readSubmissionPage, submissionQuery } from "./submissionWorkflow";
import type { SubmissionFilters } from "./submissionTypes";

const PAGE_SIZE = 50;

export function SubmissionListPage({ scanner }: { scanner: boolean }) {
  const [params, setParams] = useSearchParams();
  const filters = readSubmissionFilters(params);
  const page = readSubmissionPage(params.get("page"));
  const selectedId = params.get("submission") ?? "";
  const filtersQuery = submissionQuery(filters);
  const requestParams = new URLSearchParams(filtersQuery);
  requestParams.set("page", String(page));
  requestParams.set("size", String(PAGE_SIZE));
  const query = requestParams.toString();
  const options = useQuery({ queryKey: ["submissions", "filters"], queryFn: getSubmissionFilters });
  const list = useQuery({ queryKey: ["submissions", "list", query], queryFn: () => getSubmissions(query) });

  function apply(next: SubmissionFilters) {
    setParams(submissionQuery(next));
  }
  function changePage(nextPage: number) {
    const next = new URLSearchParams(params);
    if (nextPage === 0) next.delete("page");
    else next.set("page", String(nextPage));
    setParams(next);
  }
  function clear() {
    apply(EMPTY_SUBMISSION_FILTERS);
  }

  return (
    <div className="page-stack">
      <section className="page-heading">
        <div className="page-icon"><ClipboardList size={22} aria-hidden="true" /></div>
        <div><span className="eyebrow">SUBMITTED SCRIPTS</span>
          <h1>{scanner ? "My submissions" : "All submissions"}</h1>
          <p>Filter submitted scripts and open their details and page images.</p>
        </div>
      </section>
      {scanner && <div><Button asChild><Link to="/workspace/new-submission"><Plus size={16} /> New submission</Link></Button></div>}
      <Card>
        <CardHeader><CardTitle>Filters</CardTitle><CardDescription>Combine filters to narrow the list.</CardDescription></CardHeader>
        <CardContent>
          {options.isPending ? <Skeleton className="h-24 w-full" /> : options.isError ? (
            <Alert variant="destructive"><AlertTitle>Could not load filters</AlertTitle>
              <AlertDescription>{options.error.message}</AlertDescription>
              <Button className="mt-2" variant="secondary" onClick={() => void options.refetch()}>Try again</Button>
            </Alert>
          ) : <SubmissionFiltersForm key={filtersQuery} initial={filters} options={options.data} onApply={apply} onClear={clear} />}
        </CardContent>
      </Card>
      <Card>
        <CardHeader><CardTitle>Submissions</CardTitle>
          <CardDescription>{list.data
            ? `${list.data.submissions.length} scripts on page ${list.data.page + 1}`
            : "Submission list"}</CardDescription>
        </CardHeader>
        <CardContent>
          {list.isPending ? <div role="status" aria-label="Loading submissions" className="space-y-3">
            <Skeleton className="h-12 w-full" /><Skeleton className="h-20 w-full" /><Skeleton className="h-20 w-full" />
          </div> : list.isError ? (
            <Alert variant="destructive"><AlertTitle>Could not load submissions</AlertTitle>
              <AlertDescription>{list.error.message}</AlertDescription>
              <Button className="mt-2" variant="secondary" onClick={() => void list.refetch()}>Try again</Button>
            </Alert>
          ) : !list.data.submissions.length ? (
            <div className="scanner-empty space-y-3"><p>{page > 0 ? "No submissions on this page." : "No submissions match these filters."}</p>
              {filtersQuery && <Button variant="secondary" onClick={clear}>Clear filters</Button>}
              {!filtersQuery && scanner && <Button asChild><Link to="/workspace/new-submission">New submission</Link></Button>}
            </div>
          ) : <>
            {selectedId && !list.data.submissions.some((item) => item.submissionId === selectedId) &&
              <p className="field-error">The linked submission is not on this page.</p>}
            <SubmissionTable key={`${list.data.page}|${selectedId}`} items={list.data.submissions} scanner={list.data.scanner}
              canCorrect={list.data.examController} selectedId={selectedId} />
          </>}
          {list.isSuccess && <div className="submission-pagination">
            <Button variant="secondary" size="sm" disabled={list.data.page === 0}
              onClick={() => changePage(list.data.page - 1)}>Previous</Button>
            <span>Page {list.data.page + 1}</span>
            <Button variant="secondary" size="sm" disabled={!list.data.hasNext}
              onClick={() => changePage(list.data.page + 1)}>Next</Button>
          </div>}
        </CardContent>
      </Card>
    </div>
  );
}
