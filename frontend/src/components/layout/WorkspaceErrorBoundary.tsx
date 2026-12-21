import { Component, type ReactNode } from "react";
import { Link } from "react-router-dom";
import { Alert, AlertDescription, AlertTitle } from "@/components/ui/alert";
import { Button } from "@/components/ui/button";

export class WorkspaceErrorBoundary extends Component<{ children: ReactNode }, { failed: boolean }> {
  state = { failed: false };

  static getDerivedStateFromError() {
    return { failed: true };
  }

  render() {
    if (!this.state.failed) return this.props.children;
    return <Alert variant="destructive">
      <AlertTitle>This workspace page could not be displayed</AlertTitle>
      <AlertDescription>Try opening it again or return to the workspace home.</AlertDescription>
      <div className="mt-3 flex flex-wrap gap-2">
        <Button variant="secondary" onClick={() => this.setState({ failed: false })}>Try again</Button>
        <Button asChild variant="secondary"><Link to="/">Workspace home</Link></Button>
      </div>
    </Alert>;
  }
}
