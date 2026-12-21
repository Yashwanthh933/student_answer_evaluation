import { Fragment, useMemo, useState } from "react";
import {
  flexRender, getCoreRowModel, useReactTable,
  type ColumnDef,
} from "@tanstack/react-table";
import { ChevronDown, ChevronUp } from "lucide-react";
import { Link } from "react-router-dom";
import { Button } from "@/components/ui/button";
import { SubmissionDetails } from "./SubmissionDetails";
import { processingTone, SubmissionStatusBadge } from "./SubmissionStatusBadge";
import type { Submission } from "./submissionTypes";
import { displayStatus, identityLabel, processingLabel } from "./submissionWorkflow";

export function SubmissionTable({ items, scanner, canCorrect, selectedId = "" }: {
  items: Submission[]; scanner: boolean; canCorrect: boolean; selectedId?: string;
}) {
  const selectedIndex = items.findIndex((item) => item.submissionId === selectedId);
  const [expanded, setExpanded] = useState<string | null>(() => selectedIndex >= 0 ? selectedId : null);
  const columns = useMemo<ColumnDef<Submission>[]>(() => {
    const result: ColumnDef<Submission>[] = [
      { id: "submission", header: "Submission", cell: ({ row }) => <span title={row.original.submissionId}>
        {row.original.submissionId.slice(0, 8)}
      </span> },
      { id: "exam", header: "Exam", cell: ({ row }) => <div className="space-y-1">
        <strong>{row.original.examName}</strong><p>{row.original.subjectName}</p>
        <p>{row.original.branch} · Year {row.original.year}</p>
      </div> },
      { id: "student", header: "Student", cell: ({ row }) => row.original.studentRollNumber
        ? <div>{row.original.studentRollNumber}<p>{row.original.studentBranch || "—"} · Section {row.original.studentSection || "—"}</p></div>
        : "—" },
      { id: "identity", header: "Identity", cell: ({ row }) => {
        const item = row.original;
        const label = identityLabel(item);
        return <div className="space-y-2">
          <SubmissionStatusBadge label={label} tone={label === "Identified" ? "success" : "warning"} />
          {scanner && item.status === "SCANNED" && <Link className="scanner-link" to={`/workspace/new-submission/${item.submissionId}`}>
            Confirm student
          </Link>}
        </div>;
      } },
    ];
    if (!scanner) result.push({ id: "processing", header: "Processing", cell: ({ row }) => <div className="space-y-1">
      <SubmissionStatusBadge label={displayStatus(row.original.processingStage)} tone="info" />
      <p><SubmissionStatusBadge label={processingLabel(row.original.processingState, row.original.processingJobType)}
        tone={processingTone(row.original.processingState)} /></p>
    </div> });
    result.push(
      { id: "submitted", header: "Submitted", cell: ({ row }) => new Date(row.original.submittedAt).toLocaleString() },
      { id: "details", header: "Details", cell: ({ row }) => {
        const open = expanded === row.original.submissionId;
        return <Button variant="secondary" size="sm" aria-expanded={open}
          onClick={() => setExpanded(open ? null : row.original.submissionId)}>
          {open ? "Close" : "View"} {open ? <ChevronUp size={15} /> : <ChevronDown size={15} />}
        </Button>;
      } },
    );
    return result;
  }, [expanded, scanner]);

  const table = useReactTable({
    data: items, columns, getRowId: (item) => item.submissionId,
    getCoreRowModel: getCoreRowModel(),
  });
  return (
    <>
      <div className="submission-table-wrap">
        <table className="submission-table">
          <thead>{table.getHeaderGroups().map((group) => <tr key={group.id}>
            {group.headers.map((header) => <th key={header.id} scope="col">{flexRender(header.column.columnDef.header, header.getContext())}</th>)}
          </tr>)}</thead>
          <tbody>{table.getRowModel().rows.map((row) => <Fragment key={row.id}>
            <tr>{row.getVisibleCells().map((cell) => <td key={cell.id}>{flexRender(cell.column.columnDef.cell, cell.getContext())}</td>)}</tr>
            {expanded === row.id && <tr><td colSpan={columns.length}>
              <SubmissionDetails item={row.original} canCorrect={canCorrect} scanner={scanner} />
            </td></tr>}
          </Fragment>)}</tbody>
        </table>
      </div>
    </>
  );
}
