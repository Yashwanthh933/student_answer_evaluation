import { useState } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { UsersRound } from "lucide-react";
import type { ColumnDef } from "@tanstack/react-table";
import { Alert, AlertDescription, AlertTitle } from "@/components/ui/alert";
import { Button } from "@/components/ui/button";
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from "@/components/ui/card";
import { Skeleton } from "@/components/ui/skeleton";
import { RosterTable } from "@/features/rosters/RosterTable";
import { getFacultyProfiles, importFaculty } from "./facultyApi";
import type { FacultyProfile } from "./facultyTypes";

const columns: ColumnDef<FacultyProfile, unknown>[] = [
  { accessorKey: "username", header: "Username" },
  { accessorKey: "displayName", header: "Name" },
  { accessorKey: "email", header: "Email" },
  { accessorKey: "designation", header: "Designation" },
  { accessorKey: "primaryDepartment", header: "Primary department" },
  { accessorKey: "branch", header: "Branch" },
  { accessorKey: "status", header: "Status" },
];

export function FacultyPage() {
  const client = useQueryClient();
  const [search, setSearch] = useState("");
  const [department, setDepartment] = useState("");
  const [file, setFile] = useState<File | null>(null);
  const faculty = useQuery({ queryKey: ["faculty", "profiles"], queryFn: getFacultyProfiles });
  const imported = useMutation({
    mutationFn: importFaculty,
    onSuccess: () => void client.invalidateQueries({ queryKey: ["faculty", "profiles"] }),
  });
  const departments = [...new Set((faculty.data ?? []).map((member) => member.primaryDepartment))].sort();
  const term = search.trim().toLocaleLowerCase();
  const matching = (faculty.data ?? []).filter((member) => (!department || member.primaryDepartment === department)
    && (!term || `${member.displayName} ${member.username} ${member.email ?? ""}`.toLocaleLowerCase().includes(term)));
  return <div className="page-stack">
    <section className="page-heading"><div className="page-icon"><UsersRound size={22} aria-hidden="true" /></div>
      <div><span className="eyebrow">ROSTER MANAGEMENT</span><h1>Faculty</h1>
        <p>Import faculty and view profiles assigned to your branch.</p></div>
    </section>
    <Card><CardHeader><CardTitle>Import faculty CSV</CardTitle>
      <CardDescription>Required headings: <code>name,email</code>. Optional: <code>designation</code>. Branch is taken from your account, and a unique username is generated. Faculty can sign in with their username or email and the same password. New accounts receive a one-time temporary password.</CardDescription></CardHeader>
      <CardContent className="space-y-4">
        <form className="flex flex-wrap items-end gap-3" onSubmit={(event) => {
          event.preventDefault();
          if (file) imported.mutate(file);
        }}>
          <label className="exam-field min-w-64 flex-1">Faculty list (.csv, up to 15 MB)
            <input type="file" accept=".csv,text/csv" required disabled={imported.isPending}
              onChange={(event) => { setFile(event.target.files?.[0] ?? null); imported.reset(); }} />
          </label>
          <Button type="submit" disabled={!file || imported.isPending}>
            {imported.isPending ? "Importing…" : "Import faculty"}
          </Button>
        </form>
        {imported.isError && <Alert variant="destructive"><AlertTitle>Could not import faculty</AlertTitle>
          <AlertDescription>{imported.error.message}</AlertDescription></Alert>}
        {imported.data && <div className="space-y-3" role="status">
          <p className="text-sm font-semibold text-emerald-800">Import completed for {imported.data.branch}.</p>
          <div className="overflow-x-auto"><table className="submission-table"><caption className="sr-only">Faculty import results</caption>
            <thead><tr><th scope="col">Line</th><th scope="col">Username</th><th scope="col">Result</th><th scope="col">Details</th></tr></thead>
            <tbody>{imported.data.rows.map((row, index) => <tr key={`${row.lineNumber}-${index}`}>
              <td>{row.lineNumber}</td><td>{row.username || "—"}</td><td>{row.status}</td><td>{row.message || "—"}</td>
            </tr>)}</tbody>
          </table></div>
          {imported.data.temporaryCredentials.length > 0 && <>
            <h3 className="font-semibold">One-time temporary passwords</h3>
            <p className="text-sm text-muted-foreground">These passwords are shown only in this import response. Deliver them securely.</p>
            <div className="overflow-x-auto"><table className="submission-table"><caption className="sr-only">One-time faculty passwords</caption>
              <thead><tr><th scope="col">Username</th><th scope="col">Email</th><th scope="col">Temporary password</th></tr></thead>
              <tbody>{imported.data.temporaryCredentials.map((credential) => <tr key={credential.username}>
                <td>{credential.username}</td><td>{credential.email}</td><td><code>{credential.temporaryPassword}</code></td>
              </tr>)}</tbody>
            </table></div>
          </>}
        </div>}
      </CardContent></Card>
    <Card><CardHeader><CardTitle>Faculty profiles</CardTitle>
      <CardDescription>{faculty.data ? `${matching.length} of ${faculty.data.length} profiles assigned` : "Branch faculty roster"}</CardDescription>
    </CardHeader><CardContent className="space-y-4">
      <div className="grid gap-3 sm:grid-cols-2">
        <label className="exam-field">Search name, username, or email<input type="search" value={search} onChange={(event) => setSearch(event.target.value)} /></label>
        <label className="exam-field">Primary department<select value={department} onChange={(event) => setDepartment(event.target.value)}>
          <option value="">All profiles in this branch</option>{departments.map((value) => <option key={value}>{value}</option>)}
        </select></label>
      </div>
      {faculty.isPending ? <Skeleton className="h-24 w-full" /> : faculty.isError ? (
        <Alert variant="destructive"><AlertTitle>Could not load faculty</AlertTitle><AlertDescription>{faculty.error.message}</AlertDescription>
          <Button className="mt-2" variant="secondary" onClick={() => void faculty.refetch()}>Try again</Button></Alert>
      ) : !matching.length ? <p className="scanner-empty">{faculty.data.length ? "No profiles match these filters." : "No faculty profiles are assigned to this branch yet."}</p> : (
        <RosterTable key={`${term}-${department}`} data={matching} columns={columns} rowId={(member) => member.username} caption="Faculty profiles" />
      )}
    </CardContent></Card>
  </div>;
}
