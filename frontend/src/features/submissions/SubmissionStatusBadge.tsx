import { Badge } from "@/components/ui/badge";

type Tone = "success" | "warning" | "error" | "neutral" | "info";

export function SubmissionStatusBadge({ label, tone = "neutral" }: { label: string; tone?: Tone }) {
  const colors: Record<Tone, string> = {
    success: "border-emerald-200 bg-emerald-50 text-emerald-800",
    warning: "border-amber-200 bg-amber-50 text-amber-900",
    error: "border-red-200 bg-red-50 text-red-800",
    neutral: "border-slate-200 bg-slate-50 text-slate-700",
    info: "border-blue-200 bg-blue-50 text-blue-800",
  };
  return <Badge className={colors[tone]}>{label}</Badge>;
}

export function processingTone(state: string | null | undefined): Tone {
  if (state === "SUCCEEDED") return "success";
  if (state === "FAILED") return "error";
  if (state === "WAITING_FOR_RUBRIC" || state === "QUEUED") return "warning";
  if (state === "RUNNING") return "info";
  return "neutral";
}
