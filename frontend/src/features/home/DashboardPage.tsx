import { ArrowRight, ShieldCheck } from "lucide-react";
import { Link } from "react-router-dom";
import { Badge } from "@/components/ui/badge";
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from "@/components/ui/card";
import { useSession } from "@/features/auth/useSession";
import { NAVIGATION } from "@/lib/auth/navigation";
import { ROLE_LABELS } from "@/lib/auth/types";

export function DashboardPage() {
  const { data: session } = useSession();
  if (!session) return null;

  const items = NAVIGATION[session.role];
  const firstItems = items.slice(0, 3);

  return (
    <div className="page-stack">
      <section className="welcome-panel">
        <div>
          <span className="eyebrow">ROLE WORKSPACE</span>
          <h1>Welcome, {session.displayName || session.username}</h1>
          <p>Your workspace is ready. Choose an area to continue your work.</p>
        </div>
        <Badge className="role-badge">{ROLE_LABELS[session.role]}{session.branchScope ? ` · ${session.branchScope}` : ""}</Badge>
      </section>

      <section aria-labelledby="start-heading" className="page-section">
        <div className="section-heading">
          <div>
            <span className="eyebrow">QUICK ACCESS</span>
            <h2 id="start-heading">Start with your work</h2>
          </div>
          <span className="section-count">{items.length} available areas</span>
        </div>
        <div className="quick-access-grid">
          {firstItems.map((item) => {
            const Icon = item.icon;
            return (
              <Link className="quick-access-link" key={item.key} to={`/workspace/${item.key}`}>
                <Card className="quick-access-card">
                  <CardHeader className="flex-row items-start justify-between gap-4">
                    <span className="quick-access-icon"><Icon size={20} aria-hidden="true" /></span>
                    <ArrowRight size={18} className="quick-access-arrow" aria-hidden="true" />
                  </CardHeader>
                  <CardContent>
                    <CardTitle>{item.label}</CardTitle>
                    <CardDescription className="mt-2">{item.description}</CardDescription>
                  </CardContent>
                </Card>
              </Link>
            );
          })}
        </div>
      </section>

      <Card className="notice-card">
        <CardContent className="flex items-start gap-3 pt-5">
          <ShieldCheck className="mt-0.5 shrink-0 text-primary" size={20} aria-hidden="true" />
          <div>
            <CardTitle className="text-base">Your access follows your account role</CardTitle>
            <CardDescription className="mt-1">
              Server permissions remain active for every page and API request. The existing workflows are available while each module is migrated.
            </CardDescription>
          </div>
        </CardContent>
      </Card>
    </div>
  );
}
