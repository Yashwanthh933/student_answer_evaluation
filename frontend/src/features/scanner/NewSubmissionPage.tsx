import { useEffect, useRef, useState } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { Camera, ChevronDown, ChevronUp, FileImage, Plus, Trash2, Upload } from "lucide-react";
import { useNavigate } from "react-router-dom";
import { Alert, AlertDescription, AlertTitle } from "@/components/ui/alert";
import { Button } from "@/components/ui/button";
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from "@/components/ui/card";
import { Skeleton } from "@/components/ui/skeleton";
import { ApiError } from "@/lib/api/client";
import { getScannerExams, uploadPages } from "./scannerApi";
import type { ScriptPage, SelectedFilters } from "./scannerTypes";
import { EMPTY_FILTERS, insertPage, matchesFilters, movePage, pageFileError } from "./scannerWorkflow";

const fieldClass = "scanner-field";

export function NewSubmissionPage() {
  const navigate = useNavigate();
  const queryClient = useQueryClient();
  const examsQuery = useQuery({ queryKey: ["scanner", "open-exams"], queryFn: getScannerExams });
  const [filters, setFilters] = useState<SelectedFilters>(EMPTY_FILTERS);
  const [examId, setExamId] = useState("");
  const [pages, setPages] = useState<ScriptPage[]>([]);
  const [file, setFile] = useState<File | null>(null);
  const [position, setPosition] = useState("1");
  const [pageError, setPageError] = useState("");
  const fileInput = useRef<HTMLInputElement>(null);
  const cameraInput = useRef<HTMLInputElement>(null);
  const nextId = useRef(0);
  const previewUrls = useRef(new Set<string>());

  useEffect(() => {
    const urls = previewUrls.current;
    return () => {
      for (const url of urls) URL.revokeObjectURL(url);
      urls.clear();
    };
  }, []);

  const upload = useMutation({
    mutationFn: () => uploadPages(examId, pages),
    onSuccess: (receipt) => {
      navigate(`/workspace/new-submission/${encodeURIComponent(receipt.submissionId)}`);
    },
    onError: (error) => {
      if (error instanceof ApiError && error.status === 409) {
        setExamId("");
        void queryClient.invalidateQueries({ queryKey: ["scanner", "open-exams"] });
      }
    },
  });

  const exams = examsQuery.data?.exams ?? [];
  const matchingExams = exams.filter((exam) => matchesFilters(exam, filters));
  const selectedExam = exams.find((exam) => exam.id === examId);

  function changeFilter(field: keyof SelectedFilters, value: string) {
    const updated = { ...filters, [field]: value };
    setFilters(updated);
    if (selectedExam && !matchesFilters(selectedExam, updated)) setExamId("");
  }

  function addPage(image: File | null) {
    if (!image) {
      setPageError("Choose or capture an image first.");
      return;
    }
    const error = pageFileError(image);
    if (error) {
      setPageError(error);
      return;
    }
    const insertAt = Number(position);
    if (!Number.isInteger(insertAt) || insertAt < 1 || insertAt > pages.length + 1) {
      setPageError(`Choose a page number from 1 to ${pages.length + 1}.`);
      return;
    }
    const previewUrl = URL.createObjectURL(image);
    previewUrls.current.add(previewUrl);
    const page = { id: nextId.current++, file: image, previewUrl };
    const updated = insertPage(pages, page, insertAt);
    setPages(updated);
    setPosition(String(updated.length + 1));
    setFile(null);
    if (fileInput.current) fileInput.current.value = "";
    setPageError("");
    upload.reset();
  }

  function removePage(id: number) {
    const page = pages.find((item) => item.id === id);
    if (page) {
      URL.revokeObjectURL(page.previewUrl);
      previewUrls.current.delete(page.previewUrl);
    }
    const updated = pages.filter((item) => item.id !== id);
    setPages(updated);
    setPosition(String(updated.length + 1));
    setPageError("");
    upload.reset();
  }

  function submit() {
    if (!examId || pages.length === 0 || upload.isPending) return;
    upload.mutate();
  }

  const reference = examsQuery.data?.filters;
  const disabled = upload.isPending;

  return (
    <div className="page-stack">
      <section className="page-heading">
        <div className="page-icon"><FileImage size={22} aria-hidden="true" /></div>
        <div>
          <span className="eyebrow">SCANNER WORKSPACE</span>
          <h1>New submission</h1>
          <p>Select an open exam, add the answer-script pages in order, then confirm the student.</p>
        </div>
      </section>

      <Card>
        <CardHeader>
          <CardTitle>1. Choose an exam</CardTitle>
          <CardDescription>The current question paper is linked when you submit.</CardDescription>
        </CardHeader>
        <CardContent className="space-y-4">
          {examsQuery.isPending ? (
            <div className="space-y-3" aria-label="Loading exams" role="status">
              <Skeleton className="h-10 w-full" /><Skeleton className="h-10 w-full" />
            </div>
          ) : examsQuery.isError ? (
            <Alert variant="destructive">
              <AlertTitle>Could not load open exams</AlertTitle>
              <AlertDescription>{examsQuery.error.message}</AlertDescription>
              <Button className="mt-3" variant="secondary" onClick={() => void examsQuery.refetch()}>Try again</Button>
            </Alert>
          ) : exams.length === 0 ? (
            <Alert>
              <AlertTitle>No open exams</AlertTitle>
              <AlertDescription>An Exam Controller needs to open an exam and upload its question paper before scanning.</AlertDescription>
              <Button className="mt-3" variant="secondary" onClick={() => void examsQuery.refetch()}>Refresh exams</Button>
            </Alert>
          ) : (
            <>
              <div className="grid gap-4 sm:grid-cols-3">
                <label className={fieldClass}>Branch
                  <select value={filters.branch} disabled={disabled} onChange={(event) => changeFilter("branch", event.target.value)}>
                    <option value="">All branches</option>
                    {reference?.branches.map((branch) => <option key={branch} value={branch}>{branch}</option>)}
                  </select>
                </label>
                <label className={fieldClass}>Year
                  <select value={filters.year} disabled={disabled} onChange={(event) => changeFilter("year", event.target.value)}>
                    <option value="">All years</option>
                    {reference?.years.map((year) => <option key={year} value={year}>{year}</option>)}
                  </select>
                </label>
                <label className={fieldClass}>Semester
                  <select value={filters.semester} disabled={disabled} onChange={(event) => changeFilter("semester", event.target.value)}>
                    <option value="">All semesters</option>
                    {reference?.semesters.map((semester) => <option key={semester} value={semester}>{semester}</option>)}
                  </select>
                </label>
              </div>
              <label className={fieldClass}>Open exam
                <select value={examId} disabled={disabled} onChange={(event) => { setExamId(event.target.value); upload.reset(); }}>
                  <option value="">{matchingExams.length ? "Choose an open exam" : "No matching open exams"}</option>
                  {matchingExams.map((exam) => (
                    <option key={exam.id} value={exam.id}>
                      {exam.name} · {exam.regulation} · {exam.subjectName} ({exam.courseCode || "Code unspecified"}) · {exam.branch} · Year {exam.year}
                      {exam.semester == null ? "" : `, Semester ${exam.semester}`}
                    </option>
                  ))}
                </select>
              </label>
              {matchingExams.length === 0 && (
                <Button variant="secondary" onClick={() => setFilters(EMPTY_FILTERS)}>Clear filters</Button>
              )}
              {selectedExam && (
                <div className="scanner-summary">
                  <strong>{selectedExam.subjectName}</strong>
                  <span>{selectedExam.regulation} · {selectedExam.branch} · Year {selectedExam.year}
                    {selectedExam.semester == null ? "" : ` · Semester ${selectedExam.semester}`}</span>
                  <span>Question paper · {selectedExam.questionPaperName}</span>
                </div>
              )}
            </>
          )}
        </CardContent>
      </Card>

      <Card>
        <CardHeader>
          <CardTitle>2. Add answer-script pages</CardTitle>
          <CardDescription>Include the first page. Add JPEG or PNG images up to 15 MB each.</CardDescription>
        </CardHeader>
        <CardContent className="space-y-5">
          {!examId && <p className="text-sm text-muted-foreground">Choose an exam to enable page entry.</p>}
          {pages.length > 0 && <p className="text-sm text-muted-foreground">All queued pages will use the selected exam.</p>}
          <fieldset disabled={!examId || disabled} className="scanner-entry">
            <legend className="sr-only">Add a page</legend>
            <label className={fieldClass}>Page image
              <input ref={fileInput} type="file" accept="image/jpeg,image/png"
                onChange={(event) => { setFile(event.target.files?.[0] ?? null); setPageError(""); }} />
            </label>
            <label className={fieldClass}>Insert at page number
              <input type="number" min={1} max={pages.length + 1} step={1} value={position}
                onChange={(event) => setPosition(event.target.value)} />
            </label>
            <div className="flex flex-wrap gap-2">
              <Button onClick={() => addPage(file)}><Plus size={16} aria-hidden="true" /> Add page</Button>
              <Button variant="secondary" onClick={() => cameraInput.current?.click()}>
                <Camera size={16} aria-hidden="true" /> Capture with camera
              </Button>
            </div>
            <input ref={cameraInput} type="file" accept="image/jpeg,image/png" capture="environment" hidden
              onChange={(event) => {
                const image = event.target.files?.[0] ?? null;
                event.target.value = "";
                if (image) addPage(image);
              }} />
          </fieldset>
          {pageError && <p role="alert" className="text-sm font-medium text-red-700">{pageError}</p>}
          <section aria-labelledby="pages-heading" className="space-y-3">
            <h3 id="pages-heading" className="font-semibold">Pages added ({pages.length})</h3>
            {pages.length === 0 ? (
              <p className="scanner-empty">No pages added yet.</p>
            ) : (
              <ol className="scanner-pages">
                {pages.map((page, index) => (
                  <li key={page.id} className="scanner-page">
                    <img src={page.previewUrl} alt={`Preview of page ${index + 1}`} />
                    <strong className="flex-1 text-sm">Page {index + 1}</strong>
                    <div className="flex flex-wrap gap-1">
                      <Button variant="ghost" size="icon" aria-label={`Move page ${index + 1} up`} disabled={disabled || index === 0}
                        onClick={() => setPages((current) => movePage(current, index, index - 1))}><ChevronUp size={17} /></Button>
                      <Button variant="ghost" size="icon" aria-label={`Move page ${index + 1} down`} disabled={disabled || index === pages.length - 1}
                        onClick={() => setPages((current) => movePage(current, index, index + 1))}><ChevronDown size={17} /></Button>
                      <Button variant="ghost" size="icon" aria-label={`Remove page ${index + 1}`} disabled={disabled}
                        onClick={() => removePage(page.id)}><Trash2 size={17} /></Button>
                    </div>
                  </li>
                ))}
              </ol>
            )}
          </section>
          {upload.isError && (
            <Alert variant="destructive">
              <AlertTitle>Upload could not be completed</AlertTitle>
              <AlertDescription>{upload.error.message}</AlertDescription>
            </Alert>
          )}
          <Button disabled={!examId || pages.length === 0 || disabled} onClick={submit}>
            <Upload size={16} aria-hidden="true" /> {disabled ? "Uploading pages…" : "Submit all pages"}
          </Button>
        </CardContent>
      </Card>
    </div>
  );
}
