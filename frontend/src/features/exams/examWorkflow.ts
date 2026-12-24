import type { Exam, ExamRequest, ExamType, Regulation, SubjectOffering, ExamStatus } from "./examTypes";

export const EXAM_TYPES: { value: ExamType; label: string }[] = [
  { value: "MID_TERM_1", label: "Mid Term 1" },
  { value: "MID_TERM_2", label: "Mid Term 2" },
  { value: "END_SEMESTER", label: "End Semester" },
];

export function matchingOfferings(offerings: SubjectOffering[], branch: string, year: string, semester: string): SubjectOffering[] {
  return offerings.filter((item) => (!branch || item.branch === branch)
    && (!year || item.year === Number(year)) && (!semester || item.semester === Number(semester)));
}

export function examTypeLabel(type: ExamType, name?: string): string {
  return EXAM_TYPES.find((item) => item.value === type)?.label ?? name ?? "Legacy exam";
}

export interface ExamFormValues {
  examType: ExamType | "";
  regulation: Regulation;
  branch: string;
  year: string;
  semester: string;
  academicYear: string;
  subjectMappingId: string;
  examDate: string;
  status: ExamStatus;
}

export function examDefaults(exam?: Exam, branch?: string | null): ExamFormValues {
  const startYear = new Date().getFullYear();
  return {
    examType: exam?.examType ?? "", regulation: exam?.regulation ?? "R25",
    branch: exam?.branch ?? branch ?? "", year: exam ? String(exam.year) : "",
    semester: exam?.semester == null ? "" : String(exam.semester),
    academicYear: `${startYear}-${startYear + 1}`,
    subjectMappingId: exam?.subjectMappingId ?? "", examDate: exam?.examDate ?? "",
    status: exam?.status ?? "OPEN",
  };
}

export function examRequest(values: ExamFormValues, existing?: Exam): ExamRequest {
  if (!values.examType) throw new Error("Choose an examination type.");
  const legacy = existing && !existing.subjectMappingId ? existing : null;
  return {
    examType: values.examType, regulation: legacy?.regulation ?? values.regulation,
    subjectMappingId: legacy ? null : values.subjectMappingId,
    branch: legacy?.branch ?? values.branch,
    year: legacy?.year ?? Number(values.year),
    semester: legacy ? legacy.semester : Number(values.semester),
    examDate: values.examDate, status: values.status,
    academicYear: existing ? null : values.academicYear,
  };
}
