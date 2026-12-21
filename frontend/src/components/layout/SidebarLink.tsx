import type { ReactNode } from "react";
import { NavLink } from "react-router-dom";
import { cn } from "@/lib/utils";

export function SidebarLink({ to, label, icon, expanded, end = false, onNavigate }: {
  to: string;
  label: string;
  icon: ReactNode;
  expanded: boolean;
  end?: boolean;
  onNavigate: () => void;
}) {
  return (
    <NavLink
      end={end}
      to={to}
      aria-label={label}
      onClick={onNavigate}
      className={({ isActive }) => cn("sidebar-link", isActive && "sidebar-link-active")}
    >
      {icon}
      {expanded ? <span>{label}</span> : <span className="sidebar-tooltip" aria-hidden="true">{label}</span>}
    </NavLink>
  );
}
