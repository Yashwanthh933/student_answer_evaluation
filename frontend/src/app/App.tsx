import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { HashRouter, Navigate, Route, Routes } from "react-router-dom";
import { Toaster } from "sonner";
import { AppShell } from "@/components/layout/AppShell";
import { SessionGate } from "@/features/auth/SessionGate";
import { DashboardPage } from "@/features/home/DashboardPage";
import { WorkspacePage } from "@/features/workspace/WorkspacePage";
import { NotFoundPage } from "@/features/workspace/NotFoundPage";
import { ChangePasswordPage } from "@/features/account/ChangePasswordPage";

const queryClient = new QueryClient({
  defaultOptions: {
    queries: {
      retry: 1,
      refetchOnWindowFocus: false,
      staleTime: 30_000,
    },
  },
});

export function App() {
  return (
    <QueryClientProvider client={queryClient}>
      <HashRouter>
        <SessionGate>
          <Routes>
            <Route element={<AppShell />}>
              <Route index element={<DashboardPage />} />
              <Route path="change-password" element={<ChangePasswordPage />} />
              <Route path="workspace/:key" element={<WorkspacePage />} />
              <Route path="workspace/:key/:submissionId" element={<WorkspacePage />} />
              <Route path="not-found" element={<NotFoundPage />} />
              <Route path="*" element={<Navigate to="/not-found" replace />} />
            </Route>
          </Routes>
        </SessionGate>
      </HashRouter>
      <Toaster position="top-right" richColors closeButton />
    </QueryClientProvider>
  );
}
