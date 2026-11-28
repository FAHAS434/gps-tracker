import { screen, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { describe, expect, it, vi } from "vitest";
import { loggedInAsAdmin, mockApi } from "./fakeApi.js";
import { renderApp } from "./renderApp.jsx";

const CLIENTS = [
  { id: 2, name: "Alice", email: "alice@test.com", role: "client" },
  { id: 3, name: "Bob", email: "bob@test.com", role: "client" },
];
const VEHICLES = [
  { id: 1, name: "Dacia", plate: "A-1", imei: "111", user_id: 2 },
  { id: 2, name: "Kangoo", plate: "A-2", imei: "112", user_id: 2 },
  { id: 3, name: "208", plate: "B-1", imei: "221", user_id: 3 },
];
const base = {
  "GET /users?role=client": () => [200, CLIENTS],
  "GET /vehicles": () => [200, VEHICLES],
};

describe("Clients : modifier", () => {
  it("modifie nom + mot de passe et n'envoie que les champs changés", async () => {
    loggedInAsAdmin();
    const calls = mockApi({
      ...base,
      "PATCH /users/2": (body) => [200, { ...CLIENTS[0], ...body }],
    });
    renderApp("/clients");
    const user = userEvent.setup();
    await user.click(await screen.findByRole("button", { name: "Modifier Alice" }));
    const name = screen.getByLabelText("Nom du client");
    await user.clear(name);
    await user.type(name, "Alice Martin");
    await user.type(screen.getByLabelText("Nouveau mot de passe (facultatif)"), "NouveauMdp9");
    await user.click(screen.getByRole("button", { name: "Enregistrer" }));

    expect(await screen.findByText(/Client « Alice Martin » modifié \(nouveau mot de passe/)).toBeInTheDocument();
    expect(calls.find((c) => c.method === "PATCH").body).toEqual({ name: "Alice Martin", password: "NouveauMdp9" });
  });

  it("annuler ne change rien", async () => {
    loggedInAsAdmin();
    const calls = mockApi(base);
    renderApp("/clients");
    const user = userEvent.setup();
    await user.click(await screen.findByRole("button", { name: "Modifier Alice" }));
    await user.type(screen.getByLabelText("Nom du client"), "XXX");
    await user.click(screen.getByRole("button", { name: "Annuler" }));
    expect(screen.getByText("Alice")).toBeInTheDocument();
    expect(calls.some((c) => c.method === "PATCH")).toBe(false);
  });

  it("affiche l'erreur 409 si l'email est déjà pris", async () => {
    loggedInAsAdmin();
    mockApi({ ...base, "PATCH /users/2": () => [409, { detail: "Cet email est déjà utilisé" }] });
    renderApp("/clients");
    const user = userEvent.setup();
    await user.click(await screen.findByRole("button", { name: "Modifier Alice" }));
    const email = screen.getByLabelText("Email du client");
    await user.clear(email);
    await user.type(email, "bob@test.com");
    await user.click(screen.getByRole("button", { name: "Enregistrer" }));
    expect(await screen.findByRole("alert")).toHaveTextContent("Cet email est déjà utilisé");
  });
});

describe("Clients : supprimer", () => {
  it("demande confirmation (avec le nombre de véhicules) puis supprime", async () => {
    loggedInAsAdmin();
    const confirm = vi.spyOn(window, "confirm").mockReturnValue(true);
    const calls = mockApi({ ...base, "DELETE /users/2": () => [204, null] });
    renderApp("/clients");
    await userEvent.setup().click(await screen.findByRole("button", { name: "Supprimer Alice" }));

    expect(confirm).toHaveBeenCalledOnce();
    expect(confirm.mock.calls[0][0]).toContain("Ses 2 véhicule(s) seront aussi supprimés");
    expect(await screen.findByText("Client « Alice » supprimé avec ses 2 véhicule(s).")).toBeInTheDocument();
    expect(screen.queryByRole("cell", { name: "alice@test.com" })).not.toBeInTheDocument();
    expect(calls.some((c) => c.method === "DELETE" && c.path === "/users/2")).toBe(true);
  });

  it("si l'admin refuse la confirmation : rien n'est supprimé", async () => {
    loggedInAsAdmin();
    vi.spyOn(window, "confirm").mockReturnValue(false);
    const calls = mockApi(base);
    renderApp("/clients");
    await userEvent.setup().click(await screen.findByRole("button", { name: "Supprimer Alice" }));
    expect(screen.getByText("alice@test.com")).toBeInTheDocument();
    expect(calls.some((c) => c.method === "DELETE")).toBe(false);
  });
});

describe("Véhicules : limite de vitesse", () => {
  it("modifie la limite (et la vide = pas d'alerte)", async () => {
    loggedInAsAdmin();
    const calls = mockApi({ ...base, "PATCH /vehicles/1": (body) => [200, { ...VEHICLES[0], ...body }] });
    renderApp("/vehicles");
    const user = userEvent.setup();
    await user.click(await screen.findByRole("button", { name: "Modifier Dacia A-1" }));
    await user.type(screen.getByLabelText("Limite de vitesse du véhicule"), "80");
    await user.click(screen.getByRole("button", { name: "Enregistrer" }));
    expect(await screen.findByText("80 km/h")).toBeInTheDocument();
    expect(calls.find((c) => c.method === "PATCH").body).toEqual({ speed_limit_kmh: 80 });
  });

  it("active l'écoute à distance d'un véhicule", async () => {
    loggedInAsAdmin();
    const calls = mockApi({ ...base, "PATCH /vehicles/1": (body) => [200, { ...VEHICLES[0], ...body }] });
    renderApp("/vehicles");
    const user = userEvent.setup();
    await user.click(await screen.findByRole("button", { name: "Modifier Dacia A-1" }));
    await user.click(screen.getByLabelText("Le boîtier supporte l'écoute"));
    await user.click(screen.getByRole("button", { name: "Enregistrer" }));
    expect(await screen.findByText("Oui")).toBeInTheDocument();
    expect(calls.find((c) => c.method === "PATCH").body).toEqual({ supports_listen: true });
  });

  it("refuse une limite hors 10-250", async () => {
    loggedInAsAdmin();
    const calls = mockApi(base);
    renderApp("/vehicles");
    const user = userEvent.setup();
    await user.click(await screen.findByRole("button", { name: "Modifier Dacia A-1" }));
    await user.type(screen.getByLabelText("Limite de vitesse du véhicule"), "5");
    await user.click(screen.getByRole("button", { name: "Enregistrer" }));
    expect(screen.getByRole("alert")).toHaveTextContent("entre 10 et 250");
    expect(calls.some((c) => c.method === "PATCH")).toBe(false);
  });
});

describe("Véhicules : modifier / supprimer", () => {
  it("change le client propriétaire d'un véhicule", async () => {
    loggedInAsAdmin();
    const calls = mockApi({ ...base, "PATCH /vehicles/1": (body) => [200, { ...VEHICLES[0], ...body }] });
    renderApp("/vehicles");
    const user = userEvent.setup();
    await user.click(await screen.findByRole("button", { name: "Modifier Dacia A-1" }));
    await user.selectOptions(screen.getByLabelText("Client du véhicule"), "3");
    await user.click(screen.getByRole("button", { name: "Enregistrer" }));

    expect(await screen.findByText("Véhicule « Dacia » modifié.")).toBeInTheDocument();
    expect(calls.find((c) => c.method === "PATCH").body).toEqual({ user_id: 3 });
    expect(within(screen.getByText("Dacia").closest("tr")).getByText("Bob")).toBeInTheDocument();
  });

  it("refuse un IMEI invalide en modification sans appeler l'API", async () => {
    loggedInAsAdmin();
    const calls = mockApi(base);
    renderApp("/vehicles");
    const user = userEvent.setup();
    await user.click(await screen.findByRole("button", { name: "Modifier Dacia A-1" }));
    const imei = screen.getByLabelText("IMEI du véhicule");
    await user.clear(imei);
    await user.type(imei, "abc-1");
    await user.click(screen.getByRole("button", { name: "Enregistrer" }));
    expect(screen.getByRole("alert")).toHaveTextContent("IMEI invalide");
    expect(calls.some((c) => c.method === "PATCH")).toBe(false);
  });

  it("supprime après confirmation, et pas sans", async () => {
    loggedInAsAdmin();
    const confirm = vi.spyOn(window, "confirm").mockReturnValueOnce(false).mockReturnValueOnce(true);
    const calls = mockApi({ ...base, "DELETE /vehicles/3": () => [204, null] });
    renderApp("/vehicles");
    const user = userEvent.setup();

    await user.click(await screen.findByRole("button", { name: "Supprimer 208 B-1" }));
    expect(calls.some((c) => c.method === "DELETE")).toBe(false);
    expect(screen.getByText("208")).toBeInTheDocument();

    await user.click(screen.getByRole("button", { name: "Supprimer 208 B-1" }));
    expect(confirm.mock.calls[1][0]).toContain("« 208 » (B-1)");
    expect(await screen.findByText("Véhicule « 208 » supprimé.")).toBeInTheDocument();
    expect(screen.getByText("Liste des véhicules (2)")).toBeInTheDocument();
  });
});
