import { useForm } from "react-hook-form";
import { zodResolver } from "@hookform/resolvers/zod";
import { Button } from "@/components/ui/button";
import { markChangeSchema, type MarkChangeValues } from "@/lib/forms/markChangeSchema";

interface Props {
  initialMarks: number;
  maximumMarks: number;
  busy: boolean;
  error: string | null;
  buttonText: string;
  onSave: (marks: number, reason: string) => Promise<unknown>;
}

export function MarkChangeForm({ initialMarks, maximumMarks, busy, error, buttonText, onSave }: Props) {
  const form = useForm<MarkChangeValues>({
    resolver: zodResolver(markChangeSchema(maximumMarks)),
    defaultValues: { marks: String(initialMarks), reason: "" },
  });
  const submit = form.handleSubmit(async (values) => {
    try {
      await onSave(Number(values.marks), values.reason);
      form.reset({ marks: values.marks, reason: "" });
    } catch {
      // The parent displays the request error and the form retains its values.
    }
  });
  return <form onSubmit={submit} className="grid gap-3 md:grid-cols-[minmax(6rem,1fr)_minmax(10rem,3fr)_auto] items-start" noValidate>
    <label className="exam-field">Marks (0–{maximumMarks})
      <input type="number" min="0" max={maximumMarks} step="any" {...form.register("marks")}
        aria-invalid={Boolean(form.formState.errors.marks)} />
      {form.formState.errors.marks && <span className="text-sm text-destructive" role="alert">{form.formState.errors.marks.message}</span>}
    </label>
    <label className="exam-field">Reason for change
      <textarea rows={2} maxLength={500} {...form.register("reason")} aria-invalid={Boolean(form.formState.errors.reason)} />
      {form.formState.errors.reason && <span className="text-sm text-destructive" role="alert">{form.formState.errors.reason.message}</span>}
    </label>
    <Button type="submit" disabled={busy}>{buttonText}</Button>
    {error && <p className="text-sm text-destructive md:col-span-3" role="alert">{error}</p>}
  </form>;
}
