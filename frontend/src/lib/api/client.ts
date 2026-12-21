import axios, { AxiosError, type InternalAxiosRequestConfig } from "axios";
import { notifyErrorOnce } from "@/lib/notifications";

interface CsrfResponse {
  headerName: string;
  token: string;
}

interface ApiErrorBody {
  detail?: unknown;
  message?: unknown;
  title?: unknown;
}

export class ApiError extends Error {
  constructor(
    message: string,
    readonly status: number | null,
  ) {
    super(message);
    this.name = "ApiError";
  }
}

export const api = axios.create({
  baseURL: "/",
  withCredentials: true,
  headers: { Accept: "application/json" },
});

let csrfValue: CsrfResponse | null = null;
let csrfRequest: Promise<CsrfResponse> | null = null;

async function currentCsrf(): Promise<CsrfResponse> {
  if (csrfValue) return csrfValue;
  if (!csrfRequest) {
    csrfRequest = api.get<CsrfResponse>("/csrf").then(({ data }) => {
      csrfValue = data;
      return data;
    }).finally(() => {
      csrfRequest = null;
    });
  }
  return csrfRequest;
}

api.interceptors.request.use(async (config: InternalAxiosRequestConfig) => {
  const method = (config.method ?? "get").toLowerCase();
  if (["post", "put", "patch", "delete"].includes(method)) {
    const csrf = await currentCsrf();
    config.headers.set(csrf.headerName, csrf.token);
  }
  return config;
});

function errorMessage(error: AxiosError<unknown>): string {
  if (typeof error.response?.data === "object" && error.response.data !== null) {
    const body = error.response.data as ApiErrorBody;
    for (const value of [body.detail, body.message, body.title]) {
      if (typeof value === "string" && value.trim()) return value;
    }
  }

  switch (error.response?.status) {
    case 400:
      return "Some submitted information is invalid. Review the fields and try again.";
    case 401:
      return "Your session has expired. Sign in again to continue.";
    case 403:
      return "You do not have permission to perform this action.";
    case 404:
      return "That item could not be found. It may have changed or been removed.";
    case 409:
      return "This item changed while you were working. Refresh and try again.";
    case 500:
      return "The server could not complete the request (HTTP 500). Try again later.";
    default:
      return error.response
        ? `The request could not be completed (HTTP ${error.response.status}). Try again.`
        : "Could not reach the server. Check that the application is running.";
  }
}

api.interceptors.response.use(
  (response) => response,
  (unknownError: unknown) => {
    const error = axios.isAxiosError<unknown>(unknownError)
      ? unknownError
      : new AxiosError("Request failed");
    const status = error.response?.status ?? null;
    const message = errorMessage(error);

    if (status === 401) {
      if (window.location.pathname !== "/login") window.location.assign("/login");
    } else if (status === 403) {
      notifyErrorOnce(message);
    } else if (status === 404) {
      notifyErrorOnce(message);
    } else if (status === 500 || status === null) {
      notifyErrorOnce(message);
    }

    return Promise.reject(new ApiError(message, status));
  },
);

export function clearCsrfToken(): void {
  csrfValue = null;
  csrfRequest = null;
}

export async function signOut(): Promise<void> {
  await api.post("/logout");
  clearCsrfToken();
  window.location.assign("/login?logout");
}
