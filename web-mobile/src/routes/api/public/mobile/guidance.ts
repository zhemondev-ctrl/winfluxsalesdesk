// TanStack Start route for the WinFlux web app. Read provider secrets only on the server.
import { createFileRoute } from "@tanstack/react-router";

export const Route = createFileRoute("/api/public/mobile/guidance")({
  server: {
    handlers: {
      POST: async ({ request }) => {
        const { handleGuidance } = await import("@/lib/mobile-guidance.server");
        return handleGuidance(request);
      },
    },
  },
});
