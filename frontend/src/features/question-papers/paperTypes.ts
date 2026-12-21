export interface QuestionPaper {
  id: string;
  examId: string;
  displayFilename: string;
  uploadedAt: string;
  replaced: boolean;
}

export interface PaperState {
  current: QuestionPaper | null;
  history: QuestionPaper[];
}

export interface PaperReceipt {
  paperId: string;
}
