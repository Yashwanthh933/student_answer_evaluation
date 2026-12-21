import * as Collapsible from "@radix-ui/react-collapsible";
import * as DropdownMenu from "@radix-ui/react-dropdown-menu";
import {
  ChevronDown,
  ChevronRight,
  ClipboardCheck,
  LogOut,
  Menu,
  PanelLeftClose,
  PanelLeftOpen,
  X,
} from "lucide-react";
import { useEffect, useRef, useState } from "react";
import { Link, Outlet, useLocation } from "react-router-dom";
import { Badge } from "@/components/ui/badge";
import { Button } from "@/components/ui/button";
import { ACCOUNT_NAVIGATION_ITEM, NAVIGATION } from "@/lib/auth/navigation";
import { ROLE_LABELS, type SessionContext } from "@/lib/auth/types";
import { signOut } from "@/lib/api/client";
import { useSession } from "@/features/auth/useSession";
import { cn } from "@/lib/utils";
import { WorkspaceErrorBoundary } from "./WorkspaceErrorBoundary";
import { SidebarLink } from "./SidebarLink";
import { notifyErrorOnce } from "@/lib/notifications";

export function AppShell() {
  const { data: session } = useSession();
  const location = useLocation();
  const [sidebarExpanded, setSidebarExpanded] = useState(() => typeof window === "undefined" || window.innerWidth >= 768);
  const [mobileOpen, setMobileOpen] = useState(false);
  const main = useRef<HTMLElement>(null);
  const previousPath = useRef(location.pathname);
  const navigation = session ? NAVIGATION[session.role] : [];
  const currentItem = location.pathname === "/change-password"
    ? ACCOUNT_NAVIGATION_ITEM
    : navigation.find((item) => item.key === location.pathname.split("/")[2]);

  useEffect(() => {
    document.title = `${currentItem?.label ?? "Workspace home"} · Answer Script App`;
  }, [currentItem?.label]);

  useEffect(() => {
    if (previousPath.current === location.pathname) return;
    previousPath.current = location.pathname;
    main.current?.focus({ preventScroll: true });
    window.scrollTo({ top: 0 });
  }, [location.pathname]);

  return (
    <div className="app-frame">
      <button className="skip-content" type="button" onClick={() => main.current?.focus()}>Skip to content</button>
      {mobileOpen && <button className="sidebar-backdrop" aria-label="Close navigation" onClick={() => setMobileOpen(false)} />}
      <aside className={cn("app-sidebar", sidebarExpanded ? "sidebar-wide" : "sidebar-narrow", mobileOpen && "mobile-open")}>
        <div className="sidebar-brand">
          <span className="brand-mark" aria-hidden="true"><ClipboardCheck size={22} /></span>
          {sidebarExpanded && <span className="brand-name">Script<span>Desk</span></span>}
          <Button
            variant="ghost"
            size="icon"
            className="sidebar-mobile-close md:hidden"
            aria-label="Close navigation"
            onClick={() => setMobileOpen(false)}
          >
            <X size={18} />
          </Button>
        </div>

        <div className="sidebar-role">
          {sidebarExpanded ? (
            <>
              <span className="role-label">SIGNED IN AS</span>
              <strong>{session ? ROLE_LABELS[session.role] : "Workspace"}</strong>
              {session?.role === "BRANCH_EXAM_CONTROLLER" && session.branchScope && (
                <Badge className="mt-2">{session.branchScope}</Badge>
              )}
            </>
          ) : (
            <span aria-label={session ? ROLE_LABELS[session.role] : "Workspace"} className="role-dot" />
          )}
        </div>

        <Collapsible.Root defaultOpen className="sidebar-group">
          <Collapsible.Trigger className="sidebar-group-trigger">
            <span>{sidebarExpanded ? "WORKSPACE" : "MENU"}</span>
            {sidebarExpanded && <ChevronDown size={15} aria-hidden="true" />}
          </Collapsible.Trigger>
          <Collapsible.Content>
            <nav aria-label="Workspace navigation" className="sidebar-navigation">
              <SidebarLink end to="/" label="Workspace home" expanded={sidebarExpanded}
                onNavigate={() => setMobileOpen(false)} icon={<ClipboardCheck size={18} aria-hidden="true" />} />
              {navigation.map((item) => {
                const Icon = item.icon;
                return (
                  <SidebarLink key={item.key} to={`/workspace/${item.key}`} label={item.label}
                    expanded={sidebarExpanded} onNavigate={() => setMobileOpen(false)}
                    icon={<Icon size={18} aria-hidden="true" />} />
                );
              })}
            </nav>
          </Collapsible.Content>
        </Collapsible.Root>

        <div className="sidebar-footer">
          {sidebarExpanded && <span>Answer Script App</span>}
          <Button
            variant="ghost"
            size="icon"
            className="sidebar-collapse hidden md:inline-flex"
            aria-label={sidebarExpanded ? "Collapse sidebar" : "Expand sidebar"}
            aria-expanded={sidebarExpanded}
            onClick={() => setSidebarExpanded((expanded) => !expanded)}
          >
            {sidebarExpanded ? <PanelLeftClose size={18} /> : <PanelLeftOpen size={18} />}
          </Button>
        </div>
      </aside>

      <div className="app-main">
        <header className="app-topbar">
          <div className="topbar-leading">
            <Button
              variant="ghost"
              size="icon"
              className="md:hidden"
              aria-label={mobileOpen ? "Close navigation" : "Open navigation"}
              aria-expanded={mobileOpen}
              onClick={() => {
                setSidebarExpanded(true);
                setMobileOpen((open) => !open);
              }}
            >
              <Menu size={20} />
            </Button>
            <Breadcrumb label={currentItem?.label ?? "Workspace home"} />
          </div>
          {session && <AccountMenu session={session} />}
        </header>
        <main id="main-content" ref={main} className="app-content" tabIndex={-1}>
          <WorkspaceErrorBoundary key={location.pathname}><Outlet /></WorkspaceErrorBoundary>
        </main>
      </div>
    </div>
  );
}

function Breadcrumb({ label }: { label: string }) {
  return (
    <nav aria-label="Breadcrumb" className="breadcrumb">
      <Link to="/">Workspace</Link>
      <ChevronRight size={15} aria-hidden="true" />
      <span aria-current="page">{label}</span>
    </nav>
  );
}

function AccountMenu({ session }: { session: SessionContext }) {
  async function handleSignOut() {
    try {
      await signOut();
    } catch (error) {
      if (error instanceof Error) notifyErrorOnce(error.message);
    }
  }

  return (
    <DropdownMenu.Root>
      <DropdownMenu.Trigger asChild>
        <button className="account-trigger" aria-label={`Account menu for ${session.displayName || session.username}`}>
          <span className="account-avatar" aria-hidden="true">
            {(session.displayName || session.username).slice(0, 1).toUpperCase()}
          </span>
          <span className="account-copy">
            <strong>{session.displayName || session.username}</strong>
            <small>{ROLE_LABELS[session.role]}</small>
          </span>
          <ChevronDown size={16} aria-hidden="true" />
        </button>
      </DropdownMenu.Trigger>
      <DropdownMenu.Portal>
        <DropdownMenu.Content align="end" sideOffset={8} className="account-menu">
          <DropdownMenu.Label className="account-menu-label">
            Signed in as <strong>{session.username}</strong>
          </DropdownMenu.Label>
          <DropdownMenu.Separator className="account-menu-separator" />
          <DropdownMenu.Item asChild>
            <Link to="/change-password" className="account-menu-item">Change password</Link>
          </DropdownMenu.Item>
          <DropdownMenu.Item className="account-menu-item" onSelect={(event) => {
            event.preventDefault();
            void handleSignOut();
          }}>
            <LogOut size={16} aria-hidden="true" /> Sign out
          </DropdownMenu.Item>
        </DropdownMenu.Content>
      </DropdownMenu.Portal>
    </DropdownMenu.Root>
  );
}
