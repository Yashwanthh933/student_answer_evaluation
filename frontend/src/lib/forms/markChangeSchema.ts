import { z } from "zod";

export function markChangeSchema(maximum: number) {
  return z.object({
    marks: z.string().trim().min(1, "Enter a mark.").refine((value) => {
      const marks = Number(value);
      return Number.isFinite(marks) && marks >= 0 && marks <= maximum;
    }, `Enter a mark between 0 and ${maximum}.`),
    reason: z.string().trim().min(1, "Enter a reason for this change.").max(500, "Use 500 characters or fewer."),
  });
}

export type MarkChangeValues = z.infer<ReturnType<typeof markChangeSchema>>;
