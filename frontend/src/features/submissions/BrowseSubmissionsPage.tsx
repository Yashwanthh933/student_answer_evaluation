import { useQuery } from "@tanstack/react-query";
import { ChevronDown, FolderTree } from "lucide-react";
import { Link } from "react-router-dom";
import { Alert, AlertDescription, AlertTitle } from "@/components/ui/alert";
import { Button } from "@/components/ui/button";
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from "@/components/ui/card";
import { Skeleton } from "@/components/ui/skeleton";
import { getBrowseGroups } from "./submissionApi";
import type { BrowseGroup } from "./submissionTypes";
import { groupBrowse, sumBrowseCounts } from "./submissionWorkflow";

function counts(groups: BrowseGroup[]): string {
  const total = sumBrowseCounts(groups);
  return `${total.submissionCount} ${total.submissionCount === 1 ? "submission" : "submissions"} · ${total.identifiedCount} identified · ${total.needsStudentCount} need a student`;
}

function listLink(path: string, filters: Record<string, string>): string {
  const query = new URLSearchParams(filters).toString();
  return `/workspace/${path}?${query}`;
}

export function BrowseSubmissionsPage({ scanner }: { scanner: boolean }) {
  const browse = useQuery({ queryKey: ["submissions", "browse"], queryFn: getBrowseGroups });
  const listPath = scanner ? "my-submissions" : "submissions";
  const branches = groupBrowse(browse.data?.groups ?? []);
  return (
    <div className="page-stack">
      <section className="page-heading">
        <div className="page-icon"><FolderTree size={22} aria-hidden="true" /></div>
        <div><span className="eyebrow">SUBMISSION BROWSER</span><h1>Browse submissions</h1>
          <p>Explore submissions by branch, year, semester and examination.</p></div>
      </section>
      <div><Button asChild variant="secondary"><Link to={`/workspace/${listPath}`}>Open submissions list</Link></Button></div>
      <Card>
        <CardHeader><CardTitle>Exam groups</CardTitle><CardDescription>Expand a branch to see its years and examinations.</CardDescription></CardHeader>
        <CardContent>
          {browse.isPending ? <div className="space-y-3" role="status" aria-label="Loading exam groups">
            <Skeleton className="h-16 w-full" /><Skeleton className="h-16 w-full" />
          </div> : browse.isError ? (
            <Alert variant="destructive"><AlertTitle>Could not load exam groups</AlertTitle>
              <AlertDescription>{browse.error.message}</AlertDescription>
              <Button className="mt-2" variant="secondary" onClick={() => void browse.refetch()}>Try again</Button>
            </Alert>
          ) : !branches.length ? <p className="scanner-empty">No submissions to browse yet.</p> : (
            <div className="submission-tree">
              {branches.map((branch) => {
                const branchGroups = branch.years.flatMap((year) => year.semesters.flatMap((semester) => semester.exams));
                return <details key={branch.branch} className="tree-branch">
                  <summary><span><strong>{branch.branch}</strong><small>{counts(branchGroups)}</small></span><ChevronDown size={17} /></summary>
                  <div className="tree-content">
                    <Link className="scanner-link" to={listLink(listPath, { branch: branch.branch })}>View branch submissions</Link>
                    {branch.years.map((year) => {
                      const yearGroups = year.semesters.flatMap((semester) => semester.exams);
                      return <details key={year.year} className="tree-branch">
                        <summary><span><strong>Year {year.year}</strong><small>{counts(yearGroups)}</small></span><ChevronDown size={17} /></summary>
                        <div className="tree-content">
                          <Link className="scanner-link" to={listLink(listPath, { branch: branch.branch, year: String(year.year) })}>View year submissions</Link>
                          {year.semesters.map((semester) => <details key={semester.semester ?? "unspecified"} className="tree-branch">
                            <summary><span><strong>{semester.semester == null ? "Semester unspecified" : `Semester ${semester.semester}`}</strong>
                              <small>{counts(semester.exams)}</small></span><ChevronDown size={17} /></summary>
                            <div className="tree-content">
                              {semester.semester != null && <Link className="scanner-link" to={listLink(listPath, {
                                branch: branch.branch, year: String(year.year), semester: String(semester.semester),
                              })}>View semester submissions</Link>}
                              {semester.exams.map((exam) => <div key={exam.examId} className="tree-exam">
                                <Link className="scanner-link" to={listLink(listPath, { examId: exam.examId })}>{exam.examName} · {exam.subjectName}</Link>
                                <small>{counts([exam])}</small>
                              </div>)}
                            </div>
                          </details>)}
                        </div>
                      </details>;
                    })}
                  </div>
                </details>;
              })}
            </div>
          )}
        </CardContent>
      </Card>
    </div>
  );
}
