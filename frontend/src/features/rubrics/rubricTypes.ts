export interface RubricExam {
  id: string;
  name: string;
  subjectName: string;
  branch: string;
  year: number;
  status: "OPEN" | "CLOSED";
}

export interface Rubric {
  examId: string;
  rubricText: string;
  updatedAt: string | null;
  saved: boolean;
  questionNumbers: string[];
  warnings: string[];
  markingStructure: { label: string; maximumMarks: number }[];
}
