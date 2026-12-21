import { fileURLToPath } from "node:url";
import { resolve } from "node:path";
import { defineConfig, loadEnv } from "vite";
import react from "@vitejs/plugin-react";
import tailwindcss from "@tailwindcss/vite";

const frontendDirectory = fileURLToPath(new URL(".", import.meta.url));

export default defineConfig(({ mode }) => {
  const env = loadEnv(mode, frontendDirectory, "");
  const apiTarget = env.SPRING_API_TARGET || "http://localhost:8080";

  return {
    base: "/app/",
    plugins: [react(), tailwindcss()],
    resolve: {
      alias: { "@": resolve(frontendDirectory, "src") },
    },
    server: {
      host: "127.0.0.1",
      port: 5173,
      strictPort: true,
      proxy: Object.fromEntries(
        ["/api", "/csrf", "/login", "/logout", "/actuator", "/branch-submissions.html", "/browse.html",
          "/change-password.html", "/confirm-student.html", "/exams.html", "/faculty.html", "/my-review.html",
          "/my-reviews.html", "/processing.html", "/question-paper.html", "/review-result.html", "/roll-call.html",
          "/rubric.html", "/settings.html", "/students.html", "/submissions.html", "/transcription.html",
          "/upload.html", "/users.html"].map((path) => [
          path,
          { target: apiTarget, changeOrigin: false },
        ]),
      ),
    },
    build: {
      outDir: resolve(frontendDirectory, "../src/main/resources/static/app"),
      emptyOutDir: true,
    },
  };
});
