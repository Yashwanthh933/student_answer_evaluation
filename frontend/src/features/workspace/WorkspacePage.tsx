import { ArrowUpRight } from "lucide-react";
import { lazy, Suspense } from "react";
import { useParams } from "react-router-dom";
import { Alert, AlertDescription, AlertTitle } from "@/components/ui/alert";
import { Button } from "@/components/ui/button";
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from "@/components/ui/card";
import { useSession } from "@/features/auth/useSession";
import { Skeleton } from "@/components/ui/skeleton";
import { NAVIGATION } from "@/lib/auth/navigation";

const SubmissionListPage = lazy(() => import("@/features/submissions/SubmissionListPage")
  .then((module) => ({ default: module.SubmissionListPage })));
const BrowseSubmissionsPage = lazy(() => import("@/features/submissions/BrowseSubmissionsPage")
  .then((module) => ({ default: module.BrowseSubmissionsPage })));
const BranchSubmissionsPage = lazy(() => import("@/features/submissions/BranchSubmissionsPage")
  .then((module) => ({ default: module.BranchSubmissionsPage })));
const ExamsPage = lazy(() => import("@/features/exams/ExamsPage")
  .then((module) => ({ default: module.ExamsPage })));
const QuestionPapersPage = lazy(() => import("@/features/question-papers/QuestionPapersPage")
  .then((module) => ({ default: module.QuestionPapersPage })));
const StudentsPage = lazy(() => import("@/features/students/StudentsPage")
  .then((module) => ({ default: module.StudentsPage })));
const FacultyPage = lazy(() => import("@/features/faculty/FacultyPage")
  .then((module) => ({ default: module.FacultyPage })));
const RubricsPage = lazy(() => import("@/features/rubrics/RubricsPage")
  .then((module) => ({ default: module.RubricsPage })));
const ProcessingPage = lazy(() => import("@/features/processing/ProcessingPage")
  .then((module) => ({ default: module.ProcessingPage })));
const EvaluationPage = lazy(() => import("@/features/evaluation/EvaluationPage")
  .then((module) => ({ default: module.EvaluationPage })));
const RollCallPage = lazy(() => import("@/features/roll-call/RollCallPage")
  .then((module) => ({ default: module.RollCallPage })));
const ReviewsPage = lazy(() => import("@/features/reviews/ReviewsPage")
  .then((module) => ({ default: module.ReviewsPage })));
const ReviewDetailPage = lazy(() => import("@/features/reviews/ReviewDetailPage")
  .then((module) => ({ default: module.ReviewDetailPage })));
const FinalResultPage = lazy(() => import("@/features/final-marks/FinalResultPage")
  .then((module) => ({ default: module.FinalResultPage })));
const SystemPage = lazy(() => import("@/features/system/SystemPage")
  .then((module) => ({ default: module.SystemPage })));
const UsersPage = lazy(() => import("@/features/users/UsersPage")
  .then((module) => ({ default: module.UsersPage })));

const NewSubmissionPage = lazy(() => import("@/features/scanner/NewSubmissionPage")
  .then((module) => ({ default: module.NewSubmissionPage })));
const ConfirmStudentPage = lazy(() => import("@/features/scanner/ConfirmStudentPage")
  .then((module) => ({ default: module.ConfirmStudentPage })));

export function WorkspacePage() {
  const { key, submissionId } = useParams<{ key: string; submissionId: string }>();
  const { data: session } = useSession();
  if (!session) return null;

  const item = NAVIGATION[session.role].find((entry) => entry.key === key);
  if (!item) {
    return (
      <div className="page-stack">
        <Alert variant="destructive">
          <AlertTitle>This area is not available for your account</AlertTitle>
          <AlertDescription>Your account cannot open this workspace area. Return to workspace home and choose an available area.</AlertDescription>
        </Alert>
      </div>
    );
  }

  if (session.role === "SCANNER" && key === "new-submission") {
    return (
      <Suspense fallback={<Skeleton className="h-40 w-full" aria-label="Loading scanner workspace" />}>
        {submissionId
          ? <ConfirmStudentPage key={submissionId} submissionId={submissionId} />
          : <NewSubmissionPage />}
      </Suspense>
    );
  }
  if (key === "my-reviews") {
    return <Suspense fallback={<Skeleton className="h-40 w-full" aria-label="Loading reviews" />}>
      {submissionId ? <ReviewDetailPage key={submissionId} id={submissionId} /> : <ReviewsPage />}
    </Suspense>;
  }
  if (submissionId && (key === "exams" || key === "read-mark")) {
    return <Suspense fallback={<Skeleton className="h-40 w-full" aria-label="Loading final result" />}>
      <FinalResultPage key={submissionId} id={submissionId} backTo={key} />
    </Suspense>;
  }
  if (submissionId) {
    return <Alert><AlertTitle>Page not found</AlertTitle><AlertDescription>Choose an area from the workspace navigation.</AlertDescription></Alert>;
  }

  if (key === "exams" || key === "question-papers") {
    return <Suspense fallback={<Skeleton className="h-40 w-full" aria-label="Loading exam workspace" />}>
      {key === "exams" ? <ExamsPage /> : <QuestionPapersPage />}
    </Suspense>;
  }

  if (key === "students" || key === "faculty") {
    return <Suspense fallback={<Skeleton className="h-40 w-full" aria-label="Loading roster workspace" />}>
      {key === "students" ? <StudentsPage /> : <FacultyPage />}
    </Suspense>;
  }

  if (key === "roll-call") {
    return <Suspense fallback={<Skeleton className="h-40 w-full" aria-label="Loading roll call" />}><RollCallPage /></Suspense>;
  }
  if (key === "system") {
    return <Suspense fallback={<Skeleton className="h-40 w-full" aria-label="Loading system settings" />}><SystemPage /></Suspense>;
  }
  if (key === "users") {
    return <Suspense fallback={<Skeleton className="h-40 w-full" aria-label="Loading user accounts" />}><UsersPage /></Suspense>;
  }

  if (key === "rubrics" || key === "processing" || key === "read-mark" || key === "saved-results") {
    return <Suspense fallback={<Skeleton className="h-40 w-full" aria-label="Loading evaluation workspace" />}>
      {key === "rubrics" ? <RubricsPage />
        : key === "processing" ? <ProcessingPage readOnly={session.role === "SUPER_ADMIN"} />
        : <EvaluationPage key={key} readOnly={key === "saved-results"} />}
    </Suspense>;
  }

  if (key === "my-submissions" || key === "submissions" || key === "browse" || key === "branch-submissions") {
    const scanner = session.role === "SCANNER";
    return (
      <Suspense fallback={<Skeleton className="h-40 w-full" aria-label="Loading submissions workspace" />}>
        {key === "browse" ? <BrowseSubmissionsPage scanner={scanner} />
          : key === "branch-submissions" ? <BranchSubmissionsPage />
          : <SubmissionListPage scanner={scanner} />}
      </Suspense>
    );
  }

  const Icon = item.icon;
  return (
    <div className="page-stack">
      <section className="page-heading">
        <div className="page-icon"><Icon size={22} aria-hidden="true" /></div>
        <div>
          <span className="eyebrow">WORKSPACE AREA</span>
          <h1>{item.label}</h1>
          <p>{item.description}</p>
        </div>
      </section>

      <Card>
        <CardHeader>
          <CardTitle>Existing workflow</CardTitle>
          <CardDescription>
            This workflow opens on its existing application page.
          </CardDescription>
        </CardHeader>
        <CardContent>
          <Button asChild>
            <a href={item.legacyHref}>Open existing page <ArrowUpRight size={16} aria-hidden="true" /></a>
          </Button>
        </CardContent>
      </Card>

    </div>
  );
}
