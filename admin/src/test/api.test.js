import { describe, expect, it, vi } from "vitest";
import { apiFetch, errorMessage } from "../api.js";

describe("errorMessage", () => {
  it("garde un detail texte", () => {
    expect(errorMessage("Cet email est déjà utilisé", 409)).toBe("Cet email est déjà utilisé");
  });
  it("rend lisible une erreur de validation 422 de FastAPI", () => {
    const detail = [{ loc: ["body", "email"], msg: "value is not a valid email address" }];
    expect(errorMessage(detail, 422)).toBe("email : value is not a valid email address");
  });
  it("message par défaut", () => {
    expect(errorMessage(undefined, 500)).toBe("Erreur du serveur (code 500)");
  });
});

describe("apiFetch", () => {
  it("envoie le token et le JSON", async () => {
    const spy = vi.spyOn(globalThis, "fetch").mockResolvedValue(new Response("[]", { status: 200 }));
    await apiFetch("/vehicles", { method: "POST", body: { a: 1 }, token: "abc" });
    const [url, options] = spy.mock.calls[0];
    expect(url).toBe("http://localhost:8000/vehicles");
    expect(options.headers.Authorization).toBe("Bearer abc");
    expect(options.headers["Content-Type"]).toBe("application/json");
    expect(options.body).toBe('{"a":1}');
  });

  it("lance une erreur avec le code HTTP", async () => {
    vi.spyOn(globalThis, "fetch").mockResolvedValue(
      new Response(JSON.stringify({ detail: "Interdit" }), { status: 403 }),
    );
    await expect(apiFetch("/users")).rejects.toMatchObject({ status: 403, message: "Interdit" });
  });

  it("message clair si l'API est éteinte", async () => {
    vi.spyOn(globalThis, "fetch").mockRejectedValue(new TypeError("Failed to fetch"));
    await expect(apiFetch("/health")).rejects.toMatchObject({ status: 0 });
  });
});
