import { toast } from "sonner";

export function notifyErrorOnce(message: string): void {
  // Repeated requests can report the same error at the same time.
  toast.error(message, { id: `error:${message}` });
}
