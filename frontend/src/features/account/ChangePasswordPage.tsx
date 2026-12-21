import { useState } from "react";
import { useMutation, useQueryClient } from "@tanstack/react-query";
import { useForm } from "react-hook-form";
import { zodResolver } from "@hookform/resolvers/zod";
import { KeyRound } from "lucide-react";
import { z } from "zod";
import { Link } from "react-router-dom";
import { Alert, AlertDescription, AlertTitle } from "@/components/ui/alert";
import { Button } from "@/components/ui/button";
import { Card, CardContent, CardDescription, CardHeader, CardTitle } from "@/components/ui/card";
import { changePassword } from "./accountApi";

const passwordSchema = z.object({
  currentPassword: z.string().min(1, "Enter your current password."),
  newPassword: z.string().min(10, "New password must contain at least 10 characters."),
  confirmPassword: z.string(),
}).refine((values) => values.newPassword === values.confirmPassword, {
  path: ["confirmPassword"], message: "The new passwords do not match.",
});

type PasswordValues = z.infer<typeof passwordSchema>;

export function ChangePasswordPage() {
  const client = useQueryClient();
  const [message, setMessage] = useState("");
  const form = useForm<PasswordValues>({
    resolver: zodResolver(passwordSchema),
    defaultValues: { currentPassword: "", newPassword: "", confirmPassword: "" },
  });
  const save = useMutation({
    mutationFn: (values: PasswordValues) => changePassword(values.currentPassword, values.newPassword),
    onSuccess: () => {
      form.reset();
      setMessage("Password changed. You can return to the workspace.");
      void client.invalidateQueries({ queryKey: ["auth", "session"] });
    },
  });

  return <div className="page-stack max-w-2xl">
    <section className="page-heading"><div className="page-icon"><KeyRound size={22} aria-hidden="true" /></div>
      <div><span className="eyebrow">ACCOUNT SECURITY</span><h1>Change password</h1>
        <p>Enter your current password and choose a new password with at least 10 characters.</p></div>
    </section>
    <Card><CardHeader><CardTitle>Update your password</CardTitle>
      <CardDescription>Temporary passwords must be changed before using the rest of the workspace.</CardDescription></CardHeader>
      <CardContent>
        <form className="max-w-xl space-y-4" onSubmit={form.handleSubmit((values) => { setMessage(""); save.mutate(values); })} noValidate>
          <fieldset className="space-y-3" disabled={save.isPending}>
            <label className="exam-field">Current password<input type="password" autoComplete="current-password"
              {...form.register("currentPassword")} />
              {form.formState.errors.currentPassword && <span role="alert" className="field-error">{form.formState.errors.currentPassword.message}</span>}
            </label>
            <label className="exam-field">New password<input type="password" minLength={10} autoComplete="new-password"
              {...form.register("newPassword")} />
              {form.formState.errors.newPassword && <span role="alert" className="field-error">{form.formState.errors.newPassword.message}</span>}
            </label>
            <label className="exam-field">Confirm new password<input type="password" minLength={10} autoComplete="new-password"
              {...form.register("confirmPassword")} />
              {form.formState.errors.confirmPassword && <span role="alert" className="field-error">{form.formState.errors.confirmPassword.message}</span>}
            </label>
          </fieldset>
          {save.isError && <Alert variant="destructive"><AlertTitle>Could not change password</AlertTitle>
            <AlertDescription>{save.error.message}</AlertDescription></Alert>}
          {message && <p role="status" className="text-sm font-semibold text-emerald-800">{message}</p>}
          <div className="flex flex-wrap gap-2"><Button type="submit" disabled={save.isPending}>
            {save.isPending ? "Changing…" : "Change password"}</Button>
            <Button asChild variant="secondary"><Link to="/">Return to workspace</Link></Button>
          </div>
        </form>
      </CardContent></Card>
  </div>;
}
