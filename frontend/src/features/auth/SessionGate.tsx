import { useQuery } from "@tanstack/react-query";
import { type PropsWithChildren, useEffect } from "react";
import { useLocation, useNavigate } from "react-router-dom";
import { ApiError } from "@/lib/api/client";
import { getSession } from "@/lib/auth/session";
import { Alert, AlertDescription, AlertTitle } from "@/components/ui/alert";
import { Button } from "@/components/ui/button";
import { Skeleton } from "@/components/ui/skeleton";

export function SessionGate({ children }: PropsWithChildren) {
  const location = useLocation();
  const navigate = useNavigate();
  const session = useQuery({
    queryKey: ["auth", "session"],
    queryFn: getSession,
    retry: false,
    staleTime: 0,
  });

  useEffect(() => {
    if (session.data?.mustChangePassword && location.pathname !== "/change-password") {
      navigate("/change-password", { replace: true });
    }
  }, [location.pathname, navigate, session.data?.mustChangePassword]);

  if (session.isPending || (session.data?.mustChangePassword && location.pathname !== "/change-password")) {
    return <SessionLoading />;
  }

  if (session.isError) {
    const unauthorized = session.error instanceof ApiError && session.error.status === 401;
    if (unauthorized) {
      return <SessionLoading label="Taking you to sign in…" />;
    }
    return (
      <main className="gate-page">
        <Alert variant="destructive">
          <AlertTitle>Workspace could not be opened</AlertTitle>
          <AlertDescription>
            {session.error instanceof Error ? session.error.message : "Check the server and try again."}
          </AlertDescription>
        </Alert>
        <Button className="mt-5" onClick={() => void session.refetch()}>
          Try again
        </Button>
      </main>
    );
  }

  return children;
}

function SessionLoading({ label = "Loading your secure workspace…" }: { label?: string }) {
  return (
    <main className="gate-page" aria-live="polite" aria-busy="true">
      <div className="gate-card">
        <span className="eyebrow">Answer Script App</span>
        <Skeleton className="mt-4 h-8 w-56" />
        <Skeleton className="mt-3 h-4 w-80 max-w-full" />
        <p className="mt-6 text-sm text-muted-foreground">{label}</p>
      </div>
    </main>
  );
}
