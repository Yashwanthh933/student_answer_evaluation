import { useState } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { Link } from "react-router-dom";
import { Alert, AlertDescription, AlertTitle } from "@/components/ui/alert";
import { Button } from "@/components/ui/button";
import { Skeleton } from "@/components/ui/skeleton";
import { distributeAssignments, getAssignments, reassignSubmission } from "./examApi";
import type { FacultyOption, ReviewAssignment } from "./examTypes";

export function ReviewAssignmentsPanel({ examId }: { examId: string }) {
  const client = useQueryClient();
  const [page, setPage] = useState(0);
  const [selected, setSelected] = useState<string[]>([]);
  const [message, setMessage] = useState("");
  const overview = useQuery({
    queryKey: ["exams", "assignments", examId, page], queryFn: () => getAssignments(examId, page),
  });
  function refresh(message: string) {
    setMessage(message);
    void client.invalidateQueries({ queryKey: ["exams", "assignments", examId] });
  }
  const distribute = useMutation({
    mutationFn: (ids: string[]) => distributeAssignments(examId, ids),
    onSuccess: (result) => {
      setSelected([]);
      setPage(0);
      refresh(`${result.assignedCount} script(s) assigned.`);
    },
  });
  if (overview.isPending) return <Skeleton className="h-24 w-full" />;
  if (overview.isError) return <Alert variant="destructive"><AlertTitle>Could not load assignments</AlertTitle>
    <AlertDescription>{overview.error.message}</AlertDescription>
    <Button className="mt-2" variant="secondary" onClick={() => void overview.refetch()}>Try again</Button></Alert>;
  const data = overview.data;
  return <div className="space-y-4">
    <h3 className="font-semibold">Review assignments</h3>
    <p className="text-sm text-muted-foreground">{data.unassignedMarkedSubmissions} marked script(s) have no active assignment.</p>
    <fieldset disabled={distribute.isPending} className="space-y-3">
      <legend className="mb-2 text-sm font-semibold">Select faculty for distribution</legend>
      {!data.faculty.length ? <p className="text-sm text-muted-foreground">No enabled faculty accounts are available.</p> : (
        <div className="faculty-selection">{data.faculty.map((faculty) => <label key={faculty.id}>
          <input type="checkbox" checked={selected.includes(faculty.id)} onChange={(event) => {
            const checked = event.target.checked;
            setSelected((previous) => checked ? [...previous, faculty.id] : previous.filter((id) => id !== faculty.id));
          }} /> {faculty.displayName} ({faculty.username})
        </label>)}</div>
      )}
      <Button disabled={!selected.length || !data.unassignedMarkedSubmissions || distribute.isPending}
        onClick={() => distribute.mutate(data.faculty.filter((faculty) => selected.includes(faculty.id)).map((faculty) => faculty.id))}>
        {distribute.isPending ? "Distributing…" : "Distribute unassigned scripts"}
      </Button>
    </fieldset>
    {distribute.isError && <Alert variant="destructive"><AlertTitle>Distribution failed</AlertTitle><AlertDescription>{distribute.error.message}</AlertDescription></Alert>}
    {message && <p role="status" className="text-sm text-emerald-800">{message}</p>}
    <div className="space-y-3"><h4 className="font-semibold">Active assignments</h4>
      {!data.activeAssignments.items.length ? <p className="text-sm text-muted-foreground">No scripts are currently assigned.</p> :
        data.activeAssignments.items.map((assignment) => <AssignmentItem key={assignment.submissionId}
          examId={examId} assignment={assignment} faculty={data.faculty} onSaved={() => refresh("Assignment updated. The previous assignment remains in history.")} />)}
      {data.activeAssignments.totalPages > 1 && <div className="submission-pagination">
        <Button variant="secondary" size="sm" disabled={page === 0} onClick={() => setPage(page - 1)}>Previous</Button>
        <span>Page {page + 1} of {data.activeAssignments.totalPages}</span>
        <Button variant="secondary" size="sm" disabled={page + 1 >= data.activeAssignments.totalPages} onClick={() => setPage(page + 1)}>Next</Button>
      </div>}
    </div>
  </div>;
}

function AssignmentItem({ examId, assignment, faculty, onSaved }: {
  examId: string; assignment: ReviewAssignment; faculty: FacultyOption[]; onSaved: () => void;
}) {
  const [selected, setSelected] = useState(assignment.facultyId);
  const mutation = useMutation({
    mutationFn: () => reassignSubmission(examId, assignment.submissionId, selected),
    onSuccess: (result) => { setSelected(result.facultyId); onSaved(); },
  });
  const currentAvailable = faculty.some((item) => item.id === assignment.facultyId);
  return <div className="paper-history-row">
    <div className="min-w-0 flex-1 space-y-2">
      <strong className="break-all">{assignment.submissionId}</strong>
      <p className="text-sm text-muted-foreground">{assignment.facultyDisplayName} · {assignment.status.replaceAll("_", " ")}</p>
      {assignment.status === "FINALIZED" && <Link className="scanner-link" to={`/workspace/exams/${encodeURIComponent(assignment.submissionId)}`}>
        View result / correct marks
      </Link>}
      <label className="exam-field">Reassign to
        <select value={selected} disabled={mutation.isPending} onChange={(event) => setSelected(event.target.value)}>
          {!currentAvailable && <option value={assignment.facultyId}>{assignment.facultyDisplayName} (disabled)</option>}
          {faculty.map((item) => <option key={item.id} value={item.id}>{item.displayName} ({item.username})</option>)}
        </select>
      </label>
      {mutation.isError && <p role="alert" className="field-error">{mutation.error.message}</p>}
    </div>
    <Button variant="secondary" disabled={mutation.isPending || selected === assignment.facultyId || !faculty.length}
      onClick={() => mutation.mutate()}>{mutation.isPending ? "Saving…" : "Reassign"}</Button>
  </div>;
}
