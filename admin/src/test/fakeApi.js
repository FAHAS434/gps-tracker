import { vi } from "vitest";

/**
 * Remplace fetch par une fausse API.
 * routes : { "POST /auth/login": (body, headers) => [status, data], ... }
 */
export function mockApi(routes) {
  const calls = [];
  vi.spyOn(globalThis, "fetch").mockImplementation(async (url, options = {}) => {
    const method = options.method || "GET";
    const path = new URL(url).pathname + new URL(url).search;
    const body = options.body ? JSON.parse(options.body) : undefined;
    calls.push({ method, path, body, headers: options.headers || {} });
    const handler = routes[`${method} ${path}`];
    if (!handler) return new Response(JSON.stringify({ detail: "Not Found" }), { status: 404 });
    const [status, data] = handler(body, options.headers || {});
    return new Response(data === null ? null : JSON.stringify(data), {
      status,
      headers: { "Content-Type": "application/json" },
    });
  });
  return calls;
}

export const ADMIN = { id: 1, name: "Admin Test", email: "admin@example.com", role: "admin" };
export const CLIENT = { id: 2, name: "Client Test", email: "client@example.com", role: "client" };
export const TOKEN = { access_token: "tok-admin", token_type: "bearer", expires_in: 3600 };

/** Simule un admin déjà connecté (session dans localStorage). */
export function loggedInAsAdmin() {
  localStorage.setItem(
    "gps_admin_session",
    JSON.stringify({ token: "tok-admin", expiresAt: Date.now() + 3_600_000, user: ADMIN }),
  );
}
