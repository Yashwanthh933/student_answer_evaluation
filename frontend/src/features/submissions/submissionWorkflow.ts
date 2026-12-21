import type {
  BrowseGroup, IdentityFilter, Submission, SubmissionFilters,
} from "./submissionTypes";

export const EMPTY_SUBMISSION_FILTERS: SubmissionFilters = {
  examId: "", subject: "", branch: "", year: "", semester: "", section: "",
  rollNumberPrefix: "", identityStatus: "",
};

const filterKeys = Object.keys(EMPTY_SUBMISSION_FILTERS) as (keyof SubmissionFilters)[];

function identityFilter(value: string): IdentityFilter {
  return value === "IDENTIFIED" || value === "NEEDS_STUDENT" || value === "FLAGGED" ? value : "";
}

export function readSubmissionFilters(params: URLSearchParams): SubmissionFilters {
  return {
    examId: params.get("examId") ?? "",
    subject: params.get("subject") ?? "",
    branch: params.get("branch") ?? "",
    year: params.get("year") ?? "",
    semester: params.get("semester") ?? "",
    section: params.get("section") ?? "",
    rollNumberPrefix: (params.get("rollNumberPrefix") ?? "").slice(0, 120),
    identityStatus: identityFilter(params.get("identityStatus") ?? ""),
  };
}

export function readSubmissionPage(value: string | null): number {
  if (value === null || !/^\d+$/.test(value)) return 0;
  const page = Number(value);
  return Number.isSafeInteger(page) && page <= 2147483647 ? page : 0;
}

export function submissionQuery(filters: SubmissionFilters): string {
  const params = new URLSearchParams();
  for (const key of filterKeys) {
    const value = filters[key].trim();
    if (value) params.set(key, value);
  }
  return params.toString();
}

export function identityLabel(item: Pick<Submission, "status" | "branchYearMismatch" | "duplicateForExam">): string {
  if (item.status !== "IDENTIFIED") return "Needs student";
  const flags = [item.branchYearMismatch ? "branch/year mismatch" : "", item.duplicateForExam ? "duplicate" : ""].filter(Boolean);
  return flags.length ? `Flagged · ${flags.join(", ")}` : "Identified";
}

export function displayStatus(value: string | null | undefined): string {
  if (!value) return "—";
  return value.toLowerCase().replaceAll("_", " ").replace(/^./, (letter) => letter.toUpperCase());
}

export function processingLabel(state: string | null | undefined, type?: string | null): string {
  if (state === "RUNNING" && type === "READ") return "Reading";
  if (state === "RUNNING" && type === "MARK") return "Marking";
  if (state === "QUEUED" && type) return `${type === "READ" ? "Reading" : "Marking"} queued`;
  return displayStatus(state);
}

export interface BrowseSemester {
  semester: number | null;
  exams: BrowseGroup[];
}

export interface BrowseYear {
  year: number;
  semesters: BrowseSemester[];
}

export interface BrowseBranch {
  branch: string;
  years: BrowseYear[];
}

export function groupBrowse(groups: BrowseGroup[]): BrowseBranch[] {
  const branches = new Map<string, BrowseBranch>();
  for (const group of groups) {
    let branch = branches.get(group.branch);
    if (!branch) {
      branch = { branch: group.branch, years: [] };
      branches.set(group.branch, branch);
    }
    let year = branch.years.find((entry) => entry.year === group.year);
    if (!year) {
      year = { year: group.year, semesters: [] };
      branch.years.push(year);
    }
    let semester = year.semesters.find((entry) => entry.semester === group.semester);
    if (!semester) {
      semester = { semester: group.semester, exams: [] };
      year.semesters.push(semester);
    }
    semester.exams.push(group);
  }
  return [...branches.values()];
}

export function sumBrowseCounts(groups: BrowseGroup[]) {
  return groups.reduce((total, group) => ({
    submissionCount: total.submissionCount + group.submissionCount,
    identifiedCount: total.identifiedCount + group.identifiedCount,
    needsStudentCount: total.needsStudentCount + group.needsStudentCount,
  }), { submissionCount: 0, identifiedCount: 0, needsStudentCount: 0 });
}
