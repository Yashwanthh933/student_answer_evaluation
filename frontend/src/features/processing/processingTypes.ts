export type JobStatus = "QUEUED" | "RUNNING" | "SUCCEEDED" | "FAILED";
export type JobType = "READ" | "MARK";
export type MarkMode = "NO_RUBRIC" | "RUBRIC";

export interface ProcessingFilters {
  status: JobStatus | "";
  type: JobType | "";
  examId: string;
  page: number;
}

export interface ExamProgress {
  examId: string;
  examName: string;
  subjectName: string;
  branch: string;
  year: number;
  identified: number;
  read: number;
  marked: number;
  failed: number;
}

export interface ProcessingDashboard {
  canRetry: boolean;
  dashboard: {
    counts: { queued: number; running: number; succeeded: number; failed: number };
    exams: ExamProgress[];
  };
}

export interface ProcessingJob {
  jobId: string;
  submissionId: string;
  examId: string;
  examName: string;
  subjectName: string;
  branch: string;
  year: number;
  type: JobType;
  markMode: MarkMode | null;
  status: JobStatus;
  attempts: number;
  modelProvider: string | null;
  modelName: string | null;
  failureReason: string | null;
  createdAt: string;
  startedAt: string | null;
  finishedAt: string | null;
  runAfter: string | null;
  retried: boolean;
}

export interface ProcessingJobs {
  canRetry: boolean;
  page: { page: number; pageSize: number; totalJobs: number; jobs: ProcessingJob[] };
}

export interface QueuedJob {
  id: string;
  submissionId: string;
  type: JobType;
  markMode: MarkMode | null;
  status: JobStatus;
  failureReason: string | null;
}
