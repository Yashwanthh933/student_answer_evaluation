import { useState } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useForm } from "react-hook-form";
import { zodResolver } from "@hookform/resolvers/zod";
import { MonitorCog } from "lucide-react";
import { Alert, AlertDescription, AlertTitle } from "@/components/ui/alert";
import { Button } from "@/components/ui/button";
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from "@/components/ui/card";
import { Skeleton } from "@/components/ui/skeleton";
import { getModelSettings, selectModel } from "./systemApi";
import { RuntimeMonitor } from "./RuntimeMonitor";
import { modelSelectionSchema } from "./systemWorkflow";
import type { ModelSettings } from "./systemTypes";

export function SystemPage() {
  return <div className="page-stack">
    <section className="page-heading">
      <div className="page-icon"><MonitorCog size={22} aria-hidden="true" /></div>
      <div><span className="eyebrow">SYSTEM WORKSPACE</span><h1>System and model settings</h1>
        <p>Monitor application status and choose the model used for evaluation.</p></div>
    </section>
    <RuntimeMonitor />
    <ModelSettingsCard />
  </div>;
}

function ModelSettingsCard() {
  const settings = useQuery({ queryKey: ["system", "models"], queryFn: getModelSettings });
  return <Card><CardHeader><CardTitle>Model selection</CardTitle>
    <CardDescription>Choose an available model for future evaluation jobs.</CardDescription></CardHeader>
    <CardContent>
      {settings.isPending ? <Skeleton className="h-32 w-full" aria-label="Loading model settings" />
        : settings.isError ? <Alert variant="destructive"><AlertTitle>Could not load model settings</AlertTitle>
          <AlertDescription>{settings.error.message}</AlertDescription>
          <Button className="mt-2" variant="secondary" onClick={() => void settings.refetch()}>Try again</Button></Alert>
        : settings.data.models.length === 0 ? <div className="scanner-empty">
          <p>No models are available in the catalog.</p>
          <Button className="mt-2" variant="secondary" onClick={() => void settings.refetch()}>Refresh</Button>
        </div> : <ModelSelectionForm settings={settings.data} />}
    </CardContent>
  </Card>;
}

function ModelSelectionForm({ settings }: { settings: ModelSettings }) {
  const client = useQueryClient();
  const [message, setMessage] = useState("");
  const form = useForm<{ modelId: string }>({
    resolver: zodResolver(modelSelectionSchema(settings.models)),
    defaultValues: { modelId: settings.selectedModelId ?? "" },
  });
  const save = useMutation({
    mutationFn: selectModel,
    onSuccess: (updated) => {
      client.setQueryData(["system", "models"], updated);
      form.reset({ modelId: updated.selectedModelId ?? "" });
      setMessage("Model selection saved.");
    },
  });
  const submit = form.handleSubmit(({ modelId }) => {
    setMessage("");
    save.mutate(modelId);
  });
  const hasAvailableModel = settings.models.some((model) => model.apiKeyPresent);
  const selected = settings.models.find((model) => model.id === settings.selectedModelId);
  return <form className="space-y-4" onSubmit={submit} noValidate>
    <p className="text-sm text-muted-foreground">
      Current selection · {selected?.modelName ?? settings.selectedModelId ?? "None"}
    </p>
    {selected && !selected.apiKeyPresent && <Alert variant="destructive"><AlertTitle>Saved model is unavailable</AlertTitle>
      <AlertDescription>Choose an available model when one appears in the catalog.</AlertDescription></Alert>}
    <fieldset className="space-y-3" disabled={save.isPending}>
      <legend className="mb-2 font-medium">Model catalog</legend>
      {settings.models.map((model) => <label key={model.id}
        className="flex items-start gap-3 rounded-lg border border-border p-3">
        <input className="mt-1" type="radio" value={model.id} disabled={!model.apiKeyPresent} {...form.register("modelId")} />
        <span><span className="block font-semibold">{model.provider} · {model.modelName}</span>
          <span className="block text-sm text-muted-foreground">{model.id} · {model.canReadImages ? "Image input supported" : "Text input only"}</span>
          {!model.apiKeyPresent && <span className="block text-sm text-amber-800">Unavailable in this environment</span>}
        </span>
      </label>)}
    </fieldset>
    {!hasAvailableModel && <p className="text-sm text-muted-foreground">No model is currently available to select.</p>}
    {form.formState.errors.modelId && <p className="text-sm text-destructive" role="alert">{form.formState.errors.modelId.message}</p>}
    {save.isError && <Alert variant="destructive"><AlertTitle>Could not save model selection</AlertTitle>
      <AlertDescription>{save.error.message}</AlertDescription></Alert>}
    {message && <p className="text-sm text-emerald-800" role="status">{message}</p>}
    <div className="flex flex-wrap gap-2">
      <Button type="submit" disabled={!hasAvailableModel || save.isPending || !form.formState.isDirty}>
        {save.isPending ? "Saving…" : "Save selection"}
      </Button>
      <Button variant="secondary" onClick={() => void client.invalidateQueries({ queryKey: ["system", "models"] })}>
        Refresh availability
      </Button>
    </div>
  </form>;
}
