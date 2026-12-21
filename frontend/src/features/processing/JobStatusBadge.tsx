import { Badge } from "@/components/ui/badge";
import type { JobStatus } from "./processingTypes";

const colors: Record<JobStatus, string> = {
  QUEUED: "border-amber-200 bg-amber-50 text-amber-900",
  RUNNING: "border-blue-200 bg-blue-50 text-blue-900",
  SUCCEEDED: "border-emerald-200 bg-emerald-50 text-emerald-900",
  FAILED: "border-red-200 bg-red-50 text-red-900",
};

export function JobStatusBadge({ status }: { status: JobStatus }) {
  return <Badge className={colors[status]}>{status.charAt(0) + status.slice(1).toLowerCase()}</Badge>;
}
