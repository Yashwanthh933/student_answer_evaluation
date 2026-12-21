import { useEffect, useRef, useState, type FormEvent } from "react";
import { useQuery } from "@tanstack/react-query";
import type { ColumnDef } from "@tanstack/react-table";
import { useSearchParams } from "react-router-dom";
import { Alert, AlertDescription, AlertTitle } from "@/components/ui/alert";
import { Button } from "@/components/ui/button";
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from "@/components/ui/card";
import { Skeleton } from "@/components/ui/skeleton";
import { useSession } from "@/features/auth/useSession";
import { RosterTable } from "@/features/rosters/RosterTable";
import { getRosterDirectory, getRosterPage } from "./studentApi";
import { StudentEditor } from "./StudentEditor";
import type { RosterGroup, Student } from "./studentTypes";

export function StudentDirectory() {
  const [params, setParams] = useSearchParams();
  const { data: session } = useSession();
  const directory = useQuery({ queryKey: ["students", "directory"], queryFn: getRosterDirectory });
  const fixedBranch = session?.branchScope ?? null;
  const branch = fixedBranch ?? params.get("branch");
  const rawYear = params.get("year");
  const year = rawYear !== null && /^[0-4]$/.test(rawYear) ? Number(rawYear) : null;
  const regulation = params.get("regulation") ?? "";

  function navigate(values: Record<string, string | null>) {
    const next = new URLSearchParams(params);
    for (const [key, value] of Object.entries(values)) {
      if (value) next.set(key, value); else next.delete(key);
    }
    setParams(next);
  }
  if (directory.isPending || !session) return <Skeleton className="h-32 w-full" />;
  if (directory.isError) return <Alert variant="destructive"><AlertTitle>Could not load student groups</AlertTitle>
    <AlertDescription>{directory.error.message}</AlertDescription>
    <Button className="mt-2" variant="secondary" onClick={() => void directory.refetch()}>Try again</Button></Alert>;

  const groups = directory.data.groups;
  const branchGroups = groups.filter((group) => group.branch === branch);
  const filtered = branchGroups.filter((group) => !regulation || (group.regulation ?? "UNSPECIFIED") === regulation);
  if (!branch) return <Card><CardHeader><CardTitle>Choose a branch</CardTitle>
    <CardDescription>Open a branch to browse its students by academic year.</CardDescription></CardHeader>
    <CardContent className="grid gap-3 sm:grid-cols-2 lg:grid-cols-3">
      {directory.data.branches.map((item) => <Button key={item} variant="secondary" className="justify-between"
        onClick={() => navigate({ branch: item, year: null, regulation: null })}>
        <span>{item}</span><span className="text-muted-foreground">{count(groups.filter((group) => group.branch === item))} students</span>
      </Button>)}
    </CardContent></Card>;

  const regulations = [...new Set(branchGroups.map((group) => group.regulation ?? "UNSPECIFIED"))].sort();
  return <div className="space-y-4">
    <div className="flex flex-wrap items-center gap-2 text-sm">
      {!fixedBranch && <Button variant="secondary" size="sm" onClick={() => navigate({ branch: null, year: null, regulation: null })}>All branches</Button>}
      <span className="font-semibold">{branch}</span>
      {year !== null && <><span aria-hidden="true">/</span><span>{yearLabel(year)}</span></>}
    </div>
    <Card><CardHeader><CardTitle>{year === null ? `${branch} academic years` : `${branch} · ${yearLabel(year)}`}</CardTitle>
      <CardDescription>Browse students by year and, when recorded, regulation.</CardDescription></CardHeader>
      <CardContent className="space-y-4">
        <label className="exam-field max-w-xs">Regulation<select value={regulation}
          onChange={(event) => navigate({ regulation: event.target.value || null })}>
          <option value="">All regulations</option>{regulations.map((value) => <option key={value} value={value}>
            {value === "UNSPECIFIED" ? "Not specified" : value}</option>)}
        </select></label>
        {year === null ? <div className="grid gap-3 sm:grid-cols-2 lg:grid-cols-3">
          {[1, 2, 3, 4, ...(filtered.some((group) => group.yearOfStudy === null) ? [0] : [])].map((value) =>
            <Button key={value} variant="secondary" className="justify-between"
              onClick={() => navigate({ year: String(value) })}>
              <span>{yearLabel(value)}</span><span className="text-muted-foreground">{count(filtered.filter((group) => (group.yearOfStudy ?? 0) === value))} students</span>
            </Button>)}
        </div> : <Button variant="secondary" size="sm" onClick={() => navigate({ year: null })}>All academic years</Button>}
      </CardContent></Card>
    {year !== null && <StudentRosterList key={`${branch}-${year}-${regulation}`} branch={branch} year={year}
      regulation={regulation} branches={directory.data.branches} />}
  </div>;
}

function count(groups: RosterGroup[]) { return groups.reduce((sum, group) => sum + group.count, 0); }
function yearLabel(year: number) { return year === 0 ? "Year not specified" : ["", "1st Year", "2nd Year", "3rd Year", "4th Year"][year]; }

function StudentRosterList({ branch, year, regulation, branches }: { branch: string; year: number; regulation: string; branches: string[] }) {
  const [params, setParams] = useSearchParams();
  const search = params.get("search") ?? "";
  const [input, setInput] = useState(search);
  const [page, setPage] = useState(0);
  const [selection, setSelection] = useState<{ student: Student; mode: "edit" | "delete" } | null>(null);
  const [notice, setNotice] = useState("");
  const editor = useRef<HTMLDivElement>(null);
  const roster = useQuery({ queryKey: ["students", "roster", branch, year, regulation, search, page],
    queryFn: () => getRosterPage({ branch, year, regulation: regulation || undefined, search: search || undefined, page }) });
  useEffect(() => { if (selection) editor.current?.scrollIntoView({ block: "nearest", behavior: "smooth" }); }, [selection]);
  function select(student: Student, mode: "edit" | "delete") { setNotice(""); setSelection({ student, mode }); }
  useEffect(() => { setInput(search); }, [search]);
  function updateSearch(value: string) {
    const next = new URLSearchParams(params);
    if (value) next.set("search", value); else next.delete("search");
    setParams(next);
    setPage(0);
    setSelection(null);
  }
  function searchRoster(event: FormEvent<HTMLFormElement>) { event.preventDefault(); updateSearch(input.trim()); }
  const columns: ColumnDef<Student, unknown>[] = [
    { accessorKey: "rollNumber", header: "Roll number" },
    { accessorKey: "name", header: "Name", cell: ({ row }) => row.original.name || "Not provided" },
    { accessorKey: "section", header: "Section" },
    { accessorKey: "regulation", header: "Regulation" },
    { id: "actions", header: "Actions", cell: ({ row }) => <div className="flex gap-2">
      <Button size="sm" variant="secondary" onClick={() => select(row.original, "edit")}>Edit</Button>
      <Button size="sm" variant="secondary" onClick={() => select(row.original, "delete")}>Delete</Button>
    </div> },
  ];
  return <div className="space-y-4">
    {notice && <p role="status" className="scanner-summary">{notice}</p>}
    {selection && <div ref={editor}><StudentEditor key={`${selection.student.id}-${selection.mode}`} student={selection.student}
      branches={branches} mode={selection.mode} onClose={() => setSelection(null)}
      onSaved={(message) => { setNotice(message); setPage(0); }} /></div>}
    <Card><CardHeader><CardTitle>Student roster</CardTitle>
      <CardDescription>{roster.data ? `${roster.data.totalCount} students · sorted by roll number` : "Students sorted by roll number"}</CardDescription>
    </CardHeader><CardContent className="space-y-4">
      <form className="roster-search" onSubmit={searchRoster}>
        <label className="exam-field">Search roll number<input type="search" value={input} onChange={(event) => setInput(event.target.value)} /></label>
        <Button type="submit">Search</Button><Button variant="secondary" onClick={() => { setInput(""); updateSearch(""); }}>Clear</Button>
      </form>
      {roster.isPending ? <Skeleton className="h-24 w-full" /> : roster.isError ? <Alert variant="destructive">
        <AlertTitle>Could not load students</AlertTitle><AlertDescription>{roster.error.message}</AlertDescription>
        <Button className="mt-2" variant="secondary" onClick={() => void roster.refetch()}>Try again</Button></Alert>
        : !roster.data.students.length ? <p className="scanner-empty">No students match this selection.</p> : <>
          <RosterTable key={page} data={roster.data.students} columns={columns} rowId={(student) => student.id} caption="Student roster" />
          {roster.data.totalCount > roster.data.pageSize && <div className="submission-pagination">
            <Button size="sm" variant="secondary" disabled={page === 0} onClick={() => { setPage(page - 1); setSelection(null); }}>Previous</Button>
            <span>Page {page + 1} of {Math.ceil(roster.data.totalCount / roster.data.pageSize)}</span>
            <Button size="sm" variant="secondary" disabled={(page + 1) * roster.data.pageSize >= roster.data.totalCount}
              onClick={() => { setPage(page + 1); setSelection(null); }}>Next</Button>
          </div>}
        </>}
    </CardContent></Card>
  </div>;
}
