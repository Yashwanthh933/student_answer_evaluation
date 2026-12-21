import { zodResolver } from "@hookform/resolvers/zod";
import { useForm } from "react-hook-form";
import { z } from "zod";
import { Button } from "@/components/ui/button";
import type { FilterOptions, SubmissionFilters } from "./submissionTypes";
import { EMPTY_SUBMISSION_FILTERS } from "./submissionWorkflow";

const schema = z.object({
  examId: z.string(), subject: z.string(), branch: z.string(), year: z.string(),
  semester: z.string(), section: z.string(),
  rollNumberPrefix: z.string().trim().max(120, "Use at most 120 characters."),
  identityStatus: z.enum(["", "IDENTIFIED", "NEEDS_STUDENT", "FLAGGED"]),
});

interface Props {
  initial: SubmissionFilters;
  options: FilterOptions;
  onApply: (filters: SubmissionFilters) => void;
  onClear: () => void;
}

export function SubmissionFiltersForm({ initial, options, onApply, onClear }: Props) {
  const form = useForm<SubmissionFilters>({ resolver: zodResolver(schema), defaultValues: initial });
  return (
    <form onSubmit={form.handleSubmit(onApply)} className="space-y-4">
      <div className="submission-filter-grid">
        <label className="scanner-field">Exam
          <select {...form.register("examId")}><option value="">All exams</option>
            {options.exams.map((exam) => <option key={exam.id} value={exam.id}>
              {exam.name} · {exam.subjectName} · {exam.branch} · Year {exam.year}
            </option>)}
          </select>
        </label>
        <label className="scanner-field">Subject
          <select {...form.register("subject")}><option value="">All subjects</option>
            {options.subjects.map((value) => <option key={value} value={value}>{value}</option>)}
          </select>
        </label>
        <label className="scanner-field">Branch
          <select {...form.register("branch")}><option value="">All branches</option>
            {options.branches.map((value) => <option key={value} value={value}>{value}</option>)}
          </select>
        </label>
        <label className="scanner-field">Year
          <select {...form.register("year")}><option value="">All years</option>
            {options.years.map((value) => <option key={value} value={value}>{value}</option>)}
          </select>
        </label>
        <label className="scanner-field">Semester
          <select {...form.register("semester")}><option value="">All semesters</option>
            {options.semesters.map((value) => <option key={value} value={value}>{value}</option>)}
          </select>
        </label>
        <label className="scanner-field">Section
          <select {...form.register("section")}><option value="">All sections</option>
            {options.sections.map((value) => <option key={value} value={value}>{value}</option>)}
          </select>
        </label>
        <label className="scanner-field">Roll number starts with
          <input type="search" maxLength={120} {...form.register("rollNumberPrefix")} />
          {form.formState.errors.rollNumberPrefix && <span role="alert" className="text-red-700">{form.formState.errors.rollNumberPrefix.message}</span>}
        </label>
        <label className="scanner-field">Identity status
          <select {...form.register("identityStatus")}>
            <option value="">All statuses</option><option value="IDENTIFIED">Identified</option>
            <option value="NEEDS_STUDENT">Needs student</option><option value="FLAGGED">Flagged</option>
          </select>
        </label>
      </div>
      <div className="flex flex-wrap gap-2">
        <Button type="submit">Apply filters</Button>
        <Button variant="secondary" onClick={() => {
          form.reset(EMPTY_SUBMISSION_FILTERS);
          onClear();
        }}>Clear filters</Button>
      </div>
    </form>
  );
}
