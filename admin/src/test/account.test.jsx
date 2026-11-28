import { screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { describe, expect, it } from "vitest";
import { validatePassword } from "../pages/AccountPage.jsx";
import { loggedInAsAdmin, mockApi } from "./fakeApi.js";
import { renderApp } from "./renderApp.jsx";

async function fill(current, next, confirm) {
  const user = userEvent.setup();
  await user.type(screen.getByLabelText("Mot de passe actuel"), current);
  await user.type(screen.getByLabelText(/^Nouveau mot de passe/), next);
  await user.type(screen.getByLabelText("Confirmer le nouveau mot de passe"), confirm);
  await user.click(screen.getByRole("button", { name: "Enregistrer" }));
}

describe("validatePassword", () => {
  it("applique les mêmes règles que le serveur", () => {
    const ok = { current: "Ancien123", next: "Nouveau123", confirm: "Nouveau123" };
    expect(validatePassword(ok)).toBe("");
    expect(validatePassword({ ...ok, current: "" })).toMatch(/actuel/);
    expect(validatePassword({ ...ok, next: "court", confirm: "court" })).toMatch(/8 caractères/);
    expect(validatePassword({ ...ok, confirm: "Autre1234" })).toMatch(/pas identiques/);
    expect(validatePassword({ current: "Same12345", next: "Same12345", confirm: "Same12345" })).toMatch(/différent/);
    expect(validatePassword({ ...ok, next: "é".repeat(40), confirm: "é".repeat(40) })).toMatch(/trop long/);
  });
});

describe("Page Mon compte", () => {
  it("est accessible depuis la barre de navigation", async () => {
    loggedInAsAdmin();
    mockApi({ "GET /users?role=client": () => [200, []], "GET /vehicles": () => [200, []] });
    renderApp("/clients");
    await userEvent.setup().click(screen.getByRole("link", { name: "Mon compte" }));
    expect(screen.getByRole("heading", { name: "Mon compte" })).toBeInTheDocument();
    expect(screen.getByText("admin@example.com · Administrateur")).toBeInTheDocument();
  });

  it("change le mot de passe", async () => {
    loggedInAsAdmin();
    const calls = mockApi({ "POST /auth/change-password": () => [204, null] });
    renderApp("/account");
    await fill("Admin123!", "NouveauAdmin1", "NouveauAdmin1");
    expect(await screen.findByText(/Mot de passe modifié/)).toBeInTheDocument();
    expect(calls[0].body).toEqual({ current_password: "Admin123!", new_password: "NouveauAdmin1" });
    expect(screen.getByLabelText("Mot de passe actuel")).toHaveValue("");
  });

  it("affiche l'erreur du serveur si le mot de passe actuel est faux (sans déconnecter)", async () => {
    loggedInAsAdmin();
    mockApi({ "POST /auth/change-password": () => [400, { detail: "Mot de passe actuel incorrect" }] });
    renderApp("/account");
    await fill("faux-mdp", "NouveauAdmin1", "NouveauAdmin1");
    expect(await screen.findByRole("alert")).toHaveTextContent("Mot de passe actuel incorrect");
    expect(screen.getByRole("heading", { name: "Mon compte" })).toBeInTheDocument();
  });

  it("n'appelle pas l'API si la confirmation diffère", async () => {
    loggedInAsAdmin();
    const calls = mockApi({});
    renderApp("/account");
    await fill("Admin123!", "NouveauAdmin1", "NouveauAdmin2");
    expect(screen.getByRole("alert")).toHaveTextContent("pas identiques");
    expect(calls).toEqual([]);
  });
});
