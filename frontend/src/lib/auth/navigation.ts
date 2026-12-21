import {
  BookOpenCheck,
  ClipboardList,
  FileCheck2,
  FileInput,
  FileText,
  GraduationCap,
  KeyRound,
  LayoutDashboard,
  ListChecks,
  MonitorCog,
  ScanLine,
  Settings2,
  Users,
  UsersRound,
  type LucideIcon,
} from "lucide-react";
import type { UserRole } from "./types";

export interface NavigationItem {
  key: string;
  label: string;
  description: string;
  legacyHref: string;
  icon: LucideIcon;
}

export const NAVIGATION: Record<UserRole, NavigationItem[]> = {
  SCANNER: [
    {
      key: "new-submission",
      label: "New submission",
      description: "Choose an open exam, add pages in order, and confirm the student roll number.",
      legacyHref: "/upload.html",
      icon: ScanLine,
    },
    {
      key: "my-submissions",
      label: "My submissions",
      description: "Review the answer scripts submitted by your account.",
      legacyHref: "/submissions.html",
      icon: FileInput,
    },
    {
      key: "browse",
      label: "Browse submissions",
      description: "Open submission groups using the available branch, year, semester, and exam filters.",
      legacyHref: "/browse.html",
      icon: ClipboardList,
    },
  ],
  BRANCH_EXAM_CONTROLLER: [
    {
      key: "exams",
      label: "Exams",
      description: "Manage examinations and review assignments within your branch.",
      legacyHref: "/exams.html",
      icon: BookOpenCheck,
    },
    {
      key: "students",
      label: "Students",
      description: "Import and manage the student roster for your assigned branch.",
      legacyHref: "/students.html",
      icon: GraduationCap,
    },
    {
      key: "faculty",
      label: "Faculty",
      description: "Import and manage faculty profiles for your branch.",
      legacyHref: "/app/#/workspace/faculty",
      icon: UsersRound,
    },
    {
      key: "branch-submissions",
      label: "Branch submissions",
      description: "Track expected students, submitted scripts, missing scripts, and processing status.",
      legacyHref: "/branch-submissions.html",
      icon: ClipboardList,
    },
    {
      key: "question-papers",
      label: "Question papers",
      description: "Upload and review question-paper versions for branch examinations.",
      legacyHref: "/question-paper.html",
      icon: FileText,
    },
    {
      key: "rubrics",
      label: "Rubrics",
      description: "Manage marking rubrics for examinations in your assigned branch.",
      legacyHref: "/rubric.html",
      icon: ListChecks,
    },
  ],
  EXAM_CONTROLLER: [
    {
      key: "exams",
      label: "Exams and assignments",
      description: "Manage examinations and distribute marked scripts to faculty reviewers.",
      legacyHref: "/exams.html",
      icon: BookOpenCheck,
    },
    {
      key: "students",
      label: "Students",
      description: "Import and manage student rosters.",
      legacyHref: "/students.html",
      icon: GraduationCap,
    },
    {
      key: "submissions",
      label: "Submissions",
      description: "Search and review submissions across examinations.",
      legacyHref: "/submissions.html",
      icon: ClipboardList,
    },
    {
      key: "browse",
      label: "Browse submissions",
      description: "Explore submissions grouped by branch, year, semester, and exam.",
      legacyHref: "/browse.html",
      icon: FileCheck2,
    },
    {
      key: "question-papers",
      label: "Question papers",
      description: "Upload and review question-paper versions.",
      legacyHref: "/question-paper.html",
      icon: FileText,
    },
    {
      key: "rubrics",
      label: "Rubrics",
      description: "Manage marking rubrics for examinations.",
      legacyHref: "/rubric.html",
      icon: ListChecks,
    },
    {
      key: "read-mark",
      label: "Read and mark",
      description: "Run reading and marking, and review saved results.",
      legacyHref: "/app/#/workspace/read-mark",
      icon: FileCheck2,
    },
    {
      key: "processing",
      label: "Processing",
      description: "Monitor processing jobs and retry failed jobs.",
      legacyHref: "/processing.html",
      icon: MonitorCog,
    },
    {
      key: "roll-call",
      label: "Roll call",
      description: "Review expected, submitted, missing, duplicate, and unlinked scripts.",
      legacyHref: "/roll-call.html",
      icon: ListChecks,
    },
  ],
  SUPER_ADMIN: [
    {
      key: "system",
      label: "System and model settings",
      description: "Select the AI model and monitor application status.",
      legacyHref: "/app/#/workspace/system",
      icon: Settings2,
    },
    {
      key: "users",
      label: "Users",
      description: "Create, enable, disable, and reset user accounts.",
      legacyHref: "/app/#/workspace/users",
      icon: Users,
    },
    {
      key: "submissions",
      label: "All submissions",
      description: "Track submitted scripts and who submitted them.",
      legacyHref: "/submissions.html",
      icon: ClipboardList,
    },
    {
      key: "browse",
      label: "Browse submissions",
      description: "Explore submissions grouped by branch, year, semester, and exam.",
      legacyHref: "/browse.html",
      icon: FileText,
    },
    {
      key: "saved-results",
      label: "Saved results",
      description: "Read saved transcriptions and marking results without starting new runs.",
      legacyHref: "/app/#/workspace/saved-results",
      icon: FileCheck2,
    },
    {
      key: "processing",
      label: "Processing monitor",
      description: "View processing jobs and application progress.",
      legacyHref: "/processing.html",
      icon: MonitorCog,
    },
    {
      key: "roll-call",
      label: "Roll call",
      description: "Review expected, submitted, missing, duplicate, and unlinked scripts.",
      legacyHref: "/roll-call.html",
      icon: ListChecks,
    },
  ],
  FACULTY: [
    {
      key: "my-reviews",
      label: "My reviews",
      description: "Review assigned scripts and submit marks without student identity details.",
      legacyHref: "/my-reviews.html",
      icon: ClipboardList,
    },
  ],
};

export const HOME_NAVIGATION_ITEM: NavigationItem = {
  key: "home",
  label: "Workspace home",
  description: "Your role-specific starting point.",
  legacyHref: "/app/",
  icon: LayoutDashboard,
};

export const ACCOUNT_NAVIGATION_ITEM: NavigationItem = {
  key: "change-password",
  label: "Change password",
  description: "Update your sign-in password.",
  legacyHref: "/app/#/change-password",
  icon: KeyRound,
};
