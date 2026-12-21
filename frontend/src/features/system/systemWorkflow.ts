import { z } from "zod";
import type { ModelOption } from "./systemTypes";

export function modelSelectionSchema(models: ModelOption[]) {
  const available = new Set(models.filter((model) => model.apiKeyPresent).map((model) => model.id));
  return z.object({
    modelId: z.string().refine((id) => available.has(id), "Choose an available model."),
  });
}

export function formatUptime(milliseconds: number): string {
  const seconds = Math.max(0, Math.floor(milliseconds / 1000));
  return `${Math.floor(seconds / 3600)}h ${Math.floor((seconds % 3600) / 60)}m ${seconds % 60}s`;
}

export function formatMemory(bytes: number): string {
  return bytes < 0 ? "Unlimited" : `${(bytes / (1024 * 1024)).toFixed(1)} MB`;
}
