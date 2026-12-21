import { Link } from "react-router-dom";
import { Button } from "@/components/ui/button";
import { Card, CardContent, CardHeader, CardTitle } from "@/components/ui/card";

export function NotFoundPage() {
  return (
    <Card className="max-w-xl">
      <CardHeader><CardTitle>Page not found</CardTitle></CardHeader>
      <CardContent>
        <p className="mb-5 text-sm text-muted-foreground">That workspace address does not exist.</p>
        <Button asChild>
          <Link to="/">Return to workspace home</Link>
        </Button>
      </CardContent>
    </Card>
  );
}
