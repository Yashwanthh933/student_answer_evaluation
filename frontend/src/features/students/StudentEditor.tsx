import { useState, type FormEvent } from "react";
import { useMutation, useQueryClient } from "@tanstack/react-query";
import { Alert, AlertDescription, AlertTitle } from "@/components/ui/alert";
import { Button } from "@/components/ui/button";
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from "@/components/ui/card";
import { deleteStudent, updateStudent } from "./studentApi";
import type { Student, StudentUpdate } from "./studentTypes";

export function StudentEditor({ student, branches, mode, onClose, onSaved }: {
  student: Student; branches: string[]; mode: "edit" | "delete"; onClose: () => void; onSaved: (message: string) => void;
}) {
  const client = useQueryClient();
  const [values, setValues] = useState<StudentUpdate>({
    rollNumber: student.rollNumber, name: student.name, branch: student.branch, yearOfStudy: student.yearOfStudy,
    section: student.section, regulation: student.regulation, updatedAt: student.updatedAt,
  });
  const mutation = useMutation({
    mutationFn: async () => {
      if (mode === "delete") await deleteStudent(student);
      else await updateStudent(student.id, values);
    },
    onSuccess: () => {
      void client.invalidateQueries({ queryKey: ["students"] });
      onSaved(mode === "delete" ? "Student deleted." : "Student updated.");
      onClose();
    },
  });
  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    mutation.mutate();
  }
  return <Card><CardHeader><CardTitle>{mode === "edit" ? "Edit student" : "Delete student"}</CardTitle>
    <CardDescription>{student.rollNumber} · {student.name || "Name not provided"}</CardDescription></CardHeader>
    <CardContent><form className="space-y-4" onSubmit={submit}>
      {mode === "edit" ? <><p className="text-sm text-muted-foreground">Changes also appear on linked submission views. The previous values are recorded.</p>
      <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
        <label className="exam-field">Roll number<input required maxLength={120} value={values.rollNumber}
          onChange={(event) => setValues({ ...values, rollNumber: event.target.value })} /></label>
        <label className="exam-field">Name<input maxLength={200} value={values.name ?? ""}
          onChange={(event) => setValues({ ...values, name: event.target.value })} /></label>
        <label className="exam-field">Branch<select required value={values.branch}
          onChange={(event) => setValues({ ...values, branch: event.target.value })}>
          {branches.map((branch) => <option key={branch}>{branch}</option>)}
        </select></label>
        <label className="exam-field">Academic year<select value={values.yearOfStudy ?? ""}
          onChange={(event) => setValues({ ...values, yearOfStudy: event.target.value ? Number(event.target.value) : null })}>
          <option value="">Not specified</option>{[1, 2, 3, 4].map((year) => <option key={year} value={year}>Year {year}</option>)}
        </select></label>
        <label className="exam-field">Section<input maxLength={80} value={values.section ?? ""}
          onChange={(event) => setValues({ ...values, section: event.target.value })} /></label>
        <label className="exam-field">Regulation<input maxLength={3} pattern="[Rr][0-9]{2}" placeholder="e.g. R23"
          value={values.regulation ?? ""} onChange={(event) => setValues({ ...values, regulation: event.target.value.toUpperCase() })} /></label>
      </div></> : <p>Delete this record permanently? Students linked to submissions or correction history cannot be deleted.</p>}
      {mutation.isError && <Alert variant="destructive"><AlertTitle>Could not {mode} student</AlertTitle>
        <AlertDescription>{mutation.error.message}</AlertDescription></Alert>}
      <div className="flex flex-wrap gap-2"><Button type="submit" variant={mode === "delete" ? "destructive" : "default"} disabled={mutation.isPending}>
        {mutation.isPending ? "Saving…" : mode === "delete" ? "Confirm deletion" : "Save changes"}</Button>
        <Button variant="secondary" onClick={onClose} disabled={mutation.isPending}>Cancel</Button></div>
    </form></CardContent></Card>;
}
