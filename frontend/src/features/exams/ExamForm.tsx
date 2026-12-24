import { useMutation, useQuery } from "@tanstack/react-query";
import { zodResolver } from "@hookform/resolvers/zod";
import { useForm } from "react-hook-form";
import { z } from "zod";
import { Alert, AlertDescription, AlertTitle } from "@/components/ui/alert";
import { Button } from "@/components/ui/button";
import { getOfferings, saveExam } from "./examApi";
import type { ControllerScope, Exam, ExamReference } from "./examTypes";
import { EXAM_TYPES, examDefaults, examRequest, matchingOfferings, type ExamFormValues } from "./examWorkflow";

function formSchema(legacy: boolean, editing: boolean) {
  return z.object({
    examType: z.enum(["", "MID_TERM_1", "MID_TERM_2", "END_SEMESTER", "LEGACY"]),
    regulation: z.enum(["R23", "R25"]), branch: z.string(), year: z.string(), semester: z.string(),
    academicYear: z.string(), subjectMappingId: z.string(), examDate: z.string().min(1, "Choose an exam date."),
    status: z.enum(["OPEN", "CLOSED"]),
  }).superRefine((values, context) => {
    if (!values.examType) context.addIssue({ code: "custom", path: ["examType"], message: "Choose an examination type." });
    if (!editing) {
      const years = /^(\d{4})-(\d{4})$/.exec(values.academicYear);
      if (!years || Number(years[2]) !== Number(years[1]) + 1) {
        context.addIssue({ code: "custom", path: ["academicYear"], message: "Enter two consecutive years, such as 2026-2027." });
      }
    }
    if (!legacy) {
      for (const field of ["branch", "year", "semester", "subjectMappingId"] as const) {
        if (!values[field]) context.addIssue({ code: "custom", path: [field], message: "Choose a value." });
      }
    }
  });
}

interface Props {
  exam?: Exam;
  reference: ExamReference;
  scope: ControllerScope;
  onSaved: (exam: Exam) => void;
}

export function ExamForm({ exam, reference, scope, onSaved }: Props) {
  const legacy = Boolean(exam && !exam.subjectMappingId);
  const form = useForm<ExamFormValues>({
    resolver: zodResolver(formSchema(legacy, Boolean(exam))),
    defaultValues: examDefaults(exam, scope.branch),
  });
  const regulation = form.watch("regulation");
  const branch = form.watch("branch");
  const year = form.watch("year");
  const semester = form.watch("semester");
  const mapping = form.watch("subjectMappingId");
  const offerings = useQuery({
    queryKey: ["exams", "offerings", regulation],
    queryFn: () => getOfferings(regulation), enabled: !legacy,
  });
  const available = offerings.data ?? [];
  const matching = matchingOfferings(available, branch, year, semester);
  const branchHasOfferings = available.some((item) => item.branch === branch);
  const branches = scope.branchScoped && scope.branch
    ? [scope.branch] : [...new Set(available.map((item) => item.branch))];
  const selected = matching.find((item) => item.id === mapping);
  const save = useMutation({
    mutationFn: (values: ExamFormValues) => saveExam(examRequest(values, exam), exam?.id),
    onSuccess: (saved) => {
      form.reset(exam ? examDefaults(saved, scope.branch) : examDefaults(undefined, scope.branch));
      onSaved(saved);
    },
  });

  function clearMapping() {
    form.setValue("subjectMappingId", "");
  }

  function fieldError(field: keyof ExamFormValues) {
    const error = form.formState.errors[field];
    return error && <span className="field-error" role="alert">{error.message}</span>;
  }

  const mappingField = form.register("subjectMappingId");
  return (
    <form className="space-y-4" onSubmit={form.handleSubmit((values) => save.mutate(values))}>
      <fieldset disabled={save.isPending} className="exam-form-grid">
        <label className="exam-field">Examination type
          <select {...form.register("examType")}><option value="">Choose a type</option>
            {exam?.examType === "LEGACY" && <option value="LEGACY">Existing exam · {exam.name}</option>}
            {EXAM_TYPES.map((type) => <option key={type.value} value={type.value}>{type.label}</option>)}
          </select>{fieldError("examType")}
        </label>
        {legacy && exam ? <>
          {[["Regulation", exam.regulation], ["Subject", exam.subjectName], ["Course code", exam.courseCode || "Unspecified"],
            ["Branch", exam.branch], ["Year", String(exam.year)], ["Semester", exam.semester == null ? "Unspecified" : String(exam.semester)]]
            .map(([label, value]) => <label key={label} className="exam-field">{label}<input readOnly value={value} /></label>)}
        </> : <>
          <label className="exam-field">Regulation
            <select {...form.register("regulation", { onChange: () => {
              clearMapping();
              form.setValue("branch", scope.branchScoped ? scope.branch ?? "" : "");
            } })}><option value="R23">R23</option><option value="R25">R25</option></select>
          </label>
          <label className="exam-field">Branch
            {scope.branchScoped ? <>
              <input readOnly value={scope.branch ?? ""} /><input type="hidden" {...form.register("branch")} />
            </> : <select {...form.register("branch", { onChange: clearMapping })}>
              <option value="">Choose a branch</option>
              {branches.map((value) => <option key={value} value={value}>{value}</option>)}
            </select>}
            {fieldError("branch")}
          </label>
          <label className="exam-field">Year
            <select {...form.register("year", { onChange: clearMapping })}><option value="">Choose a year</option>
              {reference.years.map((value) => <option key={value} value={value}>{value}</option>)}
            </select>{fieldError("year")}
          </label>
          <label className="exam-field">Semester
            <select {...form.register("semester", { onChange: clearMapping })}><option value="">Choose a semester</option>
              {reference.semesters.map((value) => <option key={value} value={value}>{value}</option>)}
            </select>{fieldError("semester")}
          </label>
          <label className="exam-field">Subject
            <select {...mappingField} disabled={!offerings.isSuccess || matching.length === 0} onChange={(event) => {
              void mappingField.onChange(event);
              const item = available.find((option) => option.id === event.target.value);
              if (item) {
                form.setValue("branch", item.branch);
                form.setValue("year", String(item.year));
                form.setValue("semester", String(item.semester));
              }
            }}>
              <option value="">{offerings.isPending ? "Loading subjects…" : matching.length ? "Choose a subject" : "No matching subjects"}</option>
              {matching.map((item) => <option key={item.id} value={item.id}>{item.subjectName} · {item.courseCode}</option>)}
            </select>{fieldError("subjectMappingId")}
          </label>
          <label className="exam-field">Course code
            <input readOnly value={selected?.courseCode ?? ""} />
          </label>
        </>}
        {!exam && <label className="exam-field">Academic year
          <input type="text" inputMode="numeric" placeholder="2026-2027" {...form.register("academicYear")} />
          {fieldError("academicYear")}
        </label>}
        <label className="exam-field">Exam date
          <input type="date" {...form.register("examDate")} />{fieldError("examDate")}
        </label>
        {exam && <label className="exam-field">Status
          <select {...form.register("status")}><option value="OPEN">Open</option><option value="CLOSED">Closed</option></select>
        </label>}
      </fieldset>
      {!legacy && offerings.isError && <Alert variant="destructive"><AlertTitle>Could not load subject catalog</AlertTitle>
        <AlertDescription>{offerings.error.message}</AlertDescription>
        <Button className="mt-2" variant="secondary" onClick={() => void offerings.refetch()}>Try again</Button></Alert>}
      {!legacy && offerings.isSuccess && branch && !branchHasOfferings && <p className="scanner-empty" role="status">
        No {regulation} courses are listed for {branch}. Choose another regulation if available.
      </p>}
      {!legacy && offerings.isSuccess && !branch && available.length === 0 && <p className="scanner-empty" role="status">
        No {regulation} courses are listed. Choose another regulation.
      </p>}
      {!legacy && offerings.isSuccess && available.length > 0 && (!branch || branchHasOfferings) && matching.length === 0 && <p className="scanner-empty" role="status">
        No {regulation} courses match the selected branch, year and semester. Change a selection to see more courses.
      </p>}
      {save.isError && <Alert variant="destructive"><AlertTitle>Exam could not be saved</AlertTitle>
        <AlertDescription>{save.error.message}</AlertDescription></Alert>}
      <Button type="submit" disabled={save.isPending || (!legacy && (!offerings.isSuccess || available.length === 0
        || matching.length === 0))}>
        {save.isPending ? "Saving…" : exam ? "Save changes" : "Create exam"}
      </Button>
    </form>
  );
}
