import { useState } from "react";
import {
  flexRender, getCoreRowModel, getPaginationRowModel, useReactTable,
  type ColumnDef, type PaginationState,
} from "@tanstack/react-table";
import { Button } from "@/components/ui/button";

export function RosterTable<T>({ data, columns, rowId, caption }: {
  data: T[];
  columns: ColumnDef<T, unknown>[];
  rowId: (row: T) => string;
  caption: string;
}) {
  const [pagination, setPagination] = useState<PaginationState>({ pageIndex: 0, pageSize: 25 });
  const table = useReactTable({
    data, columns, getRowId: rowId, state: { pagination }, onPaginationChange: setPagination,
    getCoreRowModel: getCoreRowModel(), getPaginationRowModel: getPaginationRowModel(),
  });
  return <>
    <div className="submission-table-wrap"><table className="submission-table">
      <caption className="sr-only">{caption}</caption>
      <thead>{table.getHeaderGroups().map((group) => <tr key={group.id}>
        {group.headers.map((header) => <th key={header.id} scope="col">
          {flexRender(header.column.columnDef.header, header.getContext())}
        </th>)}
      </tr>)}</thead>
      <tbody>{table.getRowModel().rows.map((row) => <tr key={row.id}>
        {row.getVisibleCells().map((cell) => <td key={cell.id}>
          {flexRender(cell.column.columnDef.cell, cell.getContext()) ?? String(cell.getValue() ?? "—")}
        </td>)}
      </tr>)}</tbody>
    </table></div>
    {table.getPageCount() > 1 && <div className="submission-pagination">
      <Button variant="secondary" size="sm" disabled={!table.getCanPreviousPage()} onClick={() => table.previousPage()}>Previous</Button>
      <span>Page {pagination.pageIndex + 1} of {table.getPageCount()}</span>
      <Button variant="secondary" size="sm" disabled={!table.getCanNextPage()} onClick={() => table.nextPage()}>Next</Button>
    </div>}
  </>;
}
