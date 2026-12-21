import { useQuery } from "@tanstack/react-query";
import { Alert, AlertDescription, AlertTitle } from "@/components/ui/alert";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from "@/components/ui/card";
import { Skeleton } from "@/components/ui/skeleton";
import { getHealthStatus, getRuntimeStatus } from "./systemApi";
import { formatMemory, formatUptime } from "./systemWorkflow";

export function RuntimeMonitor() {
  const runtime = useQuery({
    queryKey: ["system", "runtime"], queryFn: getRuntimeStatus,
    refetchInterval: (query) => query.state.status === "error" ? false : 15_000,
  });
  const health = useQuery({
    queryKey: ["system", "health"], queryFn: getHealthStatus,
    refetchInterval: (query) => query.state.status === "error" ? false : 15_000,
  });
  return <Card><CardHeader><CardTitle>Application monitor</CardTitle>
    <CardDescription>Runtime and health information refresh every 15 seconds.</CardDescription></CardHeader>
    <CardContent className="space-y-4">
      {health.isPending ? <Skeleton className="h-16 w-full" aria-label="Loading health status" />
        : health.isError ? <Alert variant="destructive"><AlertTitle>Could not load health status</AlertTitle>
          <AlertDescription>{health.error.message}</AlertDescription>
          <Button className="mt-2" variant="secondary" onClick={() => void health.refetch()}>Try again</Button></Alert>
        : <dl className="grid gap-3 sm:grid-cols-2">
          <HealthItem label="Application" status={health.data.status} />
          <HealthItem label="PostgreSQL" status={health.data.components?.db?.status ?? "UNKNOWN"} />
        </dl>}
      {runtime.isPending ? <Skeleton className="h-20 w-full" aria-label="Loading runtime information" />
        : runtime.isError ? <Alert variant="destructive"><AlertTitle>Could not load runtime information</AlertTitle>
          <AlertDescription>{runtime.error.message}</AlertDescription>
          <Button className="mt-2" variant="secondary" onClick={() => void runtime.refetch()}>Try again</Button></Alert>
        : <dl className="grid gap-3 sm:grid-cols-2 lg:grid-cols-4">
          <Metric label="Uptime" value={formatUptime(runtime.data.uptimeMillis)} />
          <Metric label="Heap in use" value={formatMemory(runtime.data.heapUsedBytes)} />
          <Metric label="Heap limit" value={formatMemory(runtime.data.heapMaxBytes)} />
          <Metric label="Available processors" value={String(runtime.data.availableProcessors)} />
        </dl>}
    </CardContent>
  </Card>;
}

function HealthItem({ label, status }: { label: string; status: string }) {
  const color = status === "UP" ? "bg-emerald-100 text-emerald-900 border-emerald-200"
    : status === "DOWN" ? "bg-red-100 text-red-900 border-red-200" : "bg-amber-100 text-amber-900 border-amber-200";
  return <div className="rounded-lg border border-border p-3">
    <dt className="text-sm text-muted-foreground">{label}</dt>
    <dd className="mt-1"><Badge className={color}>{status}</Badge></dd>
  </div>;
}

function Metric({ label, value }: { label: string; value: string }) {
  return <div className="rounded-lg border border-border p-3">
    <dt className="text-sm text-muted-foreground">{label}</dt><dd className="mt-1 font-semibold">{value}</dd>
  </div>;
}
