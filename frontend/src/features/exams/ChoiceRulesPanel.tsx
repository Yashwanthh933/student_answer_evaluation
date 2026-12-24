import { useState } from "react";
import { useMutation, useQueryClient } from "@tanstack/react-query";
import { zodResolver } from "@hookform/resolvers/zod";
import { useForm } from "react-hook-form";
import { z } from "zod";
import { Alert, AlertDescription, AlertTitle } from "@/components/ui/alert";
import { Button } from "@/components/ui/button";
import { saveChoiceRules } from "./examApi";
import type { MarkingStructure } from "./examTypes";

const schema = z.object({ rulesText: z.string() });

export function ChoiceRulesPanel({ examId, structure }: { examId: string; structure: MarkingStructure | null }) {
  const client = useQueryClient();
  const [saved, setSaved] = useState<MarkingStructure | null>(null);
  const current = saved ?? structure;
  const form = useForm<z.infer<typeof schema>>({
    resolver: zodResolver(schema), defaultValues: { rulesText: structure?.choiceRulesText ?? "" },
  });
  const mutation = useMutation({
    mutationFn: ({ rulesText }: z.infer<typeof schema>) => saveChoiceRules(examId, rulesText),
    onSuccess: (result) => {
      setSaved(result);
      form.reset({ rulesText: result.choiceRulesText ?? "" });
      void client.invalidateQueries({ queryKey: ["exams", "list"] });
    },
  });
  return <div className="space-y-4">
    <div><h3 className="font-semibold">Marking structure</h3>
      {!current?.rubricSaved ? <p className="text-sm text-muted-foreground">No rubric is saved for this exam.</p>
        : current.units.length ? <ul className="mt-2 list-inside list-disc text-sm">
          {current.units.map((unit) => <li key={unit.label}>{unit.label} · {unit.maximumMarks} marks</li>)}
        </ul> : <p className="text-sm text-muted-foreground">No scored units were found in the saved rubric.</p>}
      {current?.rubricWarnings.map((warning, index) => <p key={index} className="field-error">{warning}</p>)}
    </div>
    <form className="space-y-3" onSubmit={form.handleSubmit((values) => mutation.mutate(values))}>
      <label className="exam-field">Choice rules, one per line
        <textarea rows={4} placeholder="Q2, Q3, Q4, Q5, Q6: best 3" {...form.register("rulesText")} />
      </label>
      <p className="text-sm text-muted-foreground">
        Write comma-separated question labels, then <code>best N</code> to count the highest N marks.
        Deep Learning example: <code>Q2, Q3, Q4, Q5, Q6: best 3</code>. Items outside a choice rule are compulsory.
        Clear the text to remove all rules.
      </p>
      {current?.choiceRuleWarnings.map((warning, index) => <p key={index} className="field-error">{warning}</p>)}
      {mutation.isError && <Alert variant="destructive"><AlertTitle>Could not save rules</AlertTitle><AlertDescription>{mutation.error.message}</AlertDescription></Alert>}
      {mutation.isSuccess && <p role="status" className="text-sm text-emerald-800">Choice rules saved.</p>}
      <Button type="submit" disabled={mutation.isPending}>{mutation.isPending ? "Saving…" : "Save choice rules"}</Button>
    </form>
  </div>;
}
