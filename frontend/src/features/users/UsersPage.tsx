import { useState } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useForm } from "react-hook-form";
import { zodResolver } from "@hookform/resolvers/zod";
import { Users } from "lucide-react";
import { z } from "zod";
import { Alert, AlertDescription, AlertTitle } from "@/components/ui/alert";
import { Button } from "@/components/ui/button";
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from "@/components/ui/card";
import { Skeleton } from "@/components/ui/skeleton";
import { ROLE_LABELS, type UserRole } from "@/lib/auth/types";
import {
  createManagedUser, getManagedUsers, getUserActivity, resetUserPassword, setUserEnabled,
} from "./userApi";
import type { CreateUserRequest, ManagedUser, UserActivity } from "./userTypes";

const roles = ["SUPER_ADMIN", "EXAM_CONTROLLER", "BRANCH_EXAM_CONTROLLER", "FACULTY", "SCANNER"] as const satisfies readonly UserRole[];
const createUserSchema = z.object({
  username: z.string().trim().min(1, "Enter a username.").max(100, "Username must be 100 characters or fewer."),
  displayName: z.string().trim().min(1, "Enter a display name.").max(200, "Display name must be 200 characters or fewer."),
  role: z.enum(roles),
  branchScope: z.string(),
  initialPassword: z.string().min(10, "Password must contain at least 10 characters."),
}).superRefine((values, context) => {
  if (values.role === "BRANCH_EXAM_CONTROLLER" && !values.branchScope.trim()) {
    context.addIssue({ code: "custom", path: ["branchScope"], message: "Enter the assigned branch." });
  }
  if (values.role !== "BRANCH_EXAM_CONTROLLER" && values.branchScope.trim()) {
    context.addIssue({ code: "custom", path: ["branchScope"], message: "Branch scope is only used for a Branch Examination Controller." });
  }
});

type CreateUserValues = z.infer<typeof createUserSchema>;

export function UsersPage() {
  const client = useQueryClient();
  const [message, setMessage] = useState("");
  const users = useQuery({ queryKey: ["users", "list"], queryFn: getManagedUsers });
  const activity = useQuery({ queryKey: ["users", "activity"], queryFn: getUserActivity });
  const form = useForm<CreateUserValues>({
    resolver: zodResolver(createUserSchema),
    defaultValues: { username: "", displayName: "", role: "SCANNER", branchScope: "", initialPassword: "" },
  });
  const create = useMutation({
    mutationFn: createManagedUser,
    onSuccess: (created) => {
      setMessage(`${created.username} was created. The user must change the initial password at sign-in.`);
      form.reset({ username: "", displayName: "", role: "SCANNER", branchScope: "", initialPassword: "" });
      void client.invalidateQueries({ queryKey: ["users", "list"] });
      void client.invalidateQueries({ queryKey: ["users", "activity"] });
    },
  });

  function submit(values: CreateUserValues) {
    setMessage("");
    const request: CreateUserRequest = {
      username: values.username.trim(),
      displayName: values.displayName.trim(),
      role: values.role,
      branchScope: values.role === "BRANCH_EXAM_CONTROLLER" ? values.branchScope.trim() : null,
      initialPassword: values.initialPassword,
    };
    create.mutate(request);
  }

  return <div className="page-stack">
    <section className="page-heading"><div className="page-icon"><Users size={22} aria-hidden="true" /></div>
      <div><span className="eyebrow">ACCOUNT ADMINISTRATION</span><h1>User accounts</h1>
        <p>Create and manage accounts. Initial and reset passwords must be changed at the next sign-in.</p></div>
    </section>
    <Card><CardHeader><CardTitle>Create a user</CardTitle>
      <CardDescription>Use a unique username and an initial password with at least 10 characters.</CardDescription></CardHeader>
      <CardContent>
        <form className="space-y-4" onSubmit={form.handleSubmit(submit)} noValidate>
          <fieldset className="exam-form-grid" disabled={create.isPending}>
            <label className="exam-field">Username<input autoComplete="off" maxLength={100} {...form.register("username")} />
              <FieldError message={form.formState.errors.username?.message} /></label>
            <label className="exam-field">Display name<input maxLength={200} {...form.register("displayName")} />
              <FieldError message={form.formState.errors.displayName?.message} /></label>
            <label className="exam-field">Role<select {...form.register("role", { onChange: (event) => {
              if (event.target.value !== "BRANCH_EXAM_CONTROLLER") form.setValue("branchScope", "");
            } })}>
              {roles.map((role) => <option key={role} value={role}>{ROLE_LABELS[role]}</option>)}
            </select></label>
            {form.watch("role") === "BRANCH_EXAM_CONTROLLER" && <label className="exam-field">Assigned branch
              <input maxLength={80} placeholder="For example, CSE" {...form.register("branchScope")} />
              <FieldError message={form.formState.errors.branchScope?.message} />
            </label>}
            <label className="exam-field">Initial password<input type="password" minLength={10} autoComplete="new-password"
              {...form.register("initialPassword")} /><FieldError message={form.formState.errors.initialPassword?.message} /></label>
          </fieldset>
          {create.isError && <Alert variant="destructive"><AlertTitle>Could not create user</AlertTitle>
            <AlertDescription>{create.error.message}</AlertDescription></Alert>}
          {message && <p role="status" className="text-sm font-semibold text-emerald-800">{message}</p>}
          <Button type="submit" disabled={create.isPending}>{create.isPending ? "Creating…" : "Create user"}</Button>
        </form>
      </CardContent>
    </Card>
    <UserListCard users={users.data} isPending={users.isPending} error={users.error} onChanged={() => {
      void client.invalidateQueries({ queryKey: ["users", "list"] });
      void client.invalidateQueries({ queryKey: ["users", "activity"] });
    }} onRetry={() => void users.refetch()} />
    <ActivityCard activity={activity.data} isPending={activity.isPending} error={activity.error}
      onRetry={() => void activity.refetch()} />
  </div>;
}

function UserListCard({ users, isPending, error, onChanged, onRetry }: {
  users?: ManagedUser[]; isPending: boolean; error: Error | null; onChanged: () => void; onRetry: () => void;
}) {
  return <Card><CardHeader><CardTitle>Users</CardTitle>
    <CardDescription>{users ? `${users.length} account${users.length === 1 ? "" : "s"}` : "Account list"}</CardDescription></CardHeader>
    <CardContent>
      {isPending ? <Skeleton className="h-28 w-full" /> : error ? <Alert variant="destructive">
        <AlertTitle>Could not load users</AlertTitle><AlertDescription>{error.message}</AlertDescription>
        <Button className="mt-2" variant="secondary" onClick={onRetry}>Try again</Button></Alert>
        : !users?.length ? <p className="scanner-empty">No user accounts found.</p> : <div className="overflow-x-auto">
          <table className="submission-table"><caption className="sr-only">User accounts</caption>
            <thead><tr><th scope="col">Username</th><th scope="col">Display name</th><th scope="col">Role</th>
              <th scope="col">Branch</th><th scope="col">Enabled</th><th scope="col">Last login</th>
              <th scope="col">Created by</th><th scope="col">Actions</th></tr></thead>
            <tbody>{users.map((user) => <UserRow key={user.id} user={user} onChanged={onChanged} />)}</tbody>
          </table>
        </div>}
    </CardContent></Card>;
}

function UserRow({ user, onChanged }: { user: ManagedUser; onChanged: () => void }) {
  const [temporaryPassword, setTemporaryPassword] = useState("");
  const [message, setMessage] = useState("");
  const toggle = useMutation({
    mutationFn: () => setUserEnabled(user.username, !user.enabled),
    onSuccess: () => { setMessage(user.enabled ? "Account disabled." : "Account enabled."); onChanged(); },
  });
  const reset = useMutation({
    mutationFn: () => resetUserPassword(user.username, temporaryPassword),
    onSuccess: () => {
      setTemporaryPassword("");
      setMessage("Password reset; the user must change it at the next sign-in.");
      onChanged();
    },
  });
  return <tr>
    <td>{user.username}</td><td>{user.displayName}</td><td>{ROLE_LABELS[user.role]}</td><td>{user.branchScope || "—"}</td>
    <td>{user.enabled ? "Yes" : "No"}{user.mustChangePassword && <p className="text-xs text-muted-foreground">Password change required</p>}</td>
    <td>{formatTime(user.lastLoginAt)}</td><td>{user.createdByUsername || "Development bootstrap"}</td>
    <td><div className="min-w-56 space-y-2">
      <Button variant="secondary" size="sm" disabled={toggle.isPending} onClick={() => { setMessage(""); toggle.mutate(); }}>
        {toggle.isPending ? "Saving…" : user.enabled ? "Disable" : "Enable"}
      </Button>
      <form className="flex flex-wrap gap-2" onSubmit={(event) => {
        event.preventDefault(); setMessage(""); reset.mutate();
      }}>
        <input className="min-w-32 flex-1 rounded-md border border-border px-2 py-1 text-sm" type="password"
          minLength={10} autoComplete="new-password" aria-label={`Temporary password for ${user.username}`}
          placeholder="Temporary password" required value={temporaryPassword}
          onChange={(event) => setTemporaryPassword(event.target.value)} />
        <Button type="submit" variant="secondary" size="sm" disabled={reset.isPending}>{reset.isPending ? "Resetting…" : "Reset password"}</Button>
      </form>
      {(toggle.isError || reset.isError) && <p role="alert" className="field-error">{toggle.error?.message ?? reset.error?.message}</p>}
      {message && <p role="status" className="text-xs text-emerald-800">{message}</p>}
    </div></td>
  </tr>;
}

function ActivityCard({ activity, isPending, error, onRetry }: {
  activity?: UserActivity[]; isPending: boolean; error: Error | null; onRetry: () => void;
}) {
  return <Card><CardHeader><CardTitle>Recent account activity</CardTitle>
    <CardDescription>Latest account creation, enable/disable, and password changes.</CardDescription></CardHeader>
    <CardContent>
      {isPending ? <Skeleton className="h-24 w-full" /> : error ? <Alert variant="destructive">
        <AlertTitle>Could not load account activity</AlertTitle><AlertDescription>{error.message}</AlertDescription>
        <Button className="mt-2" variant="secondary" onClick={onRetry}>Try again</Button></Alert>
        : !activity?.length ? <p className="scanner-empty">No account changes have been recorded yet.</p> : <div className="overflow-x-auto">
          <table className="submission-table"><caption className="sr-only">Recent account activity</caption>
            <thead><tr><th scope="col">When</th><th scope="col">By</th><th scope="col">Action</th><th scope="col">Target account</th></tr></thead>
            <tbody>{activity.map((entry, index) => <tr key={`${entry.createdAt}-${index}`}>
              <td>{formatTime(entry.createdAt)}</td><td>{entry.actorUsername}</td>
              <td>{entry.action.replaceAll("_", " ")}</td><td>{entry.targetUsername}</td>
            </tr>)}</tbody>
          </table>
        </div>}
    </CardContent></Card>;
}

function FieldError({ message }: { message?: string }) {
  return message ? <span className="field-error" role="alert">{message}</span> : null;
}

function formatTime(value: string | null): string {
  return value ? new Date(value).toLocaleString() : "Never";
}
