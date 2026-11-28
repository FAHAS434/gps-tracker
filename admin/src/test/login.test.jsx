import { screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { describe, expect, it } from "vitest";
import { ADMIN, CLIENT, mockApi, TOKEN } from "./fakeApi.js";
import { renderApp } from "./renderApp.jsx";

async function fillLogin(email, password) {
  const user = userEvent.setup();
  await user.type(screen.getByLabelText("Email"), email);
  await user.type(screen.getByLabelText("Mot de passe"), password);
  await user.click(screen.getByRole("button", { name: "Se connecter" }));
}

describe("Connexion", () => {
  it("redirige vers /login si pas connecté", () => {
    renderApp("/vehicles");
    expect(screen.getByText("Espace administrateur")).toBeInTheDocument();
  });

  it("un admin se connecte et arrive sur les clients", async () => {
    mockApi({
      "POST /auth/login": () => [200, TOKEN],
      "GET /auth/me": () => [200, ADMIN],
      "GET /users?role=client": () => [200, []],
      "GET /vehicles": () => [200, []],
    });
    renderApp("/login");
    await fillLogin("Admin@Example.com ", "Admin123!");
    expect(await screen.findByRole("heading", { name: "Clients" })).toBeInTheDocument();
    expect(JSON.parse(localStorage.getItem("gps_admin_session")).token).toBe("tok-admin");
  });

  it("refuse un compte client (pas de session enregistrée)", async () => {
    mockApi({
      "POST /auth/login": () => [200, { ...TOKEN, access_token: "tok-client" }],
      "GET /auth/me": () => [200, CLIENT],
    });
    renderApp("/login");
    await fillLogin("client@example.com", "Client123!");
    expect(await screen.findByRole("alert")).toHaveTextContent("Accès réservé aux administrateurs");
    expect(localStorage.getItem("gps_admin_session")).toBeNull();
  });

  it("affiche une erreur si le mot de passe est faux", async () => {
    mockApi({ "POST /auth/login": () => [401, { detail: "Email ou mot de passe incorrect" }] });
    renderApp("/login");
    await fillLogin("admin@example.com", "faux");
    expect(await screen.findByRole("alert")).toHaveTextContent("Email ou mot de passe incorrect");
  });

  it("une session expirée renvoie à la connexion", () => {
    localStorage.setItem(
      "gps_admin_session",
      JSON.stringify({ token: "old", expiresAt: Date.now() - 1000, user: ADMIN }),
    );
    renderApp("/clients");
    expect(screen.getByText("Espace administrateur")).toBeInTheDocument();
  });
});
