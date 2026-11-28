import { screen, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { describe, expect, it } from "vitest";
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

describe("Page Clients", () => {
  it("liste les clients avec leur nombre de véhicules", async () => {
    loggedInAsAdmin();
    mockApi({ "GET /users?role=client": () => [200, CLIENTS], "GET /vehicles": () => [200, VEHICLES] });
    renderApp("/clients");
    const aliceRow = (await screen.findByText("Alice")).closest("tr");
    expect(within(aliceRow).getByText("2")).toBeInTheDocument();
    expect(within(screen.getByText("Bob").closest("tr")).getByText("1")).toBeInTheDocument();
  });

  it("crée un client avec le token admin", async () => {
    loggedInAsAdmin();
    const calls = mockApi({
      "GET /users?role=client": () => [200, []],
      "GET /vehicles": () => [200, []],
      "POST /users": (body) => [201, { id: 9, name: body.name, email: body.email, role: "client" }],
    });
    renderApp("/clients");
    const user = userEvent.setup();
    await user.type(screen.getByLabelText("Nom"), "Karim");
    await user.type(screen.getByLabelText("Email"), "karim@test.com");
    await user.type(screen.getByLabelText(/Mot de passe/), "Motdepasse1");
    await user.click(screen.getByRole("button", { name: "Créer le client" }));

    expect(await screen.findByText(/Client « Karim » créé/)).toBeInTheDocument();
    expect(screen.getByText("karim@test.com")).toBeInTheDocument();
    const post = calls.find((c) => c.method === "POST");
    expect(post.body).toEqual({ name: "Karim", email: "karim@test.com", password: "Motdepasse1", role: "client" });
    expect(post.headers.Authorization).toBe("Bearer tok-admin");
  });

  it("bloque un mot de passe trop court sans appeler l'API", async () => {
    loggedInAsAdmin();
    const calls = mockApi({ "GET /users?role=client": () => [200, []], "GET /vehicles": () => [200, []] });
    renderApp("/clients");
    const user = userEvent.setup();
    await user.type(screen.getByLabelText("Nom"), "Karim");
    await user.type(screen.getByLabelText("Email"), "karim@test.com");
    await user.type(screen.getByLabelText(/Mot de passe/), "court");
    await user.click(screen.getByRole("button", { name: "Créer le client" }));
    expect(screen.getByRole("alert")).toHaveTextContent("au moins 8 caractères");
    expect(calls.some((c) => c.method === "POST")).toBe(false);
  });

  it("affiche l'erreur 409 (email déjà utilisé)", async () => {
    loggedInAsAdmin();
    mockApi({
      "GET /users?role=client": () => [200, []],
      "GET /vehicles": () => [200, []],
      "POST /users": () => [409, { detail: "Cet email est déjà utilisé" }],
    });
    renderApp("/clients");
    const user = userEvent.setup();
    await user.type(screen.getByLabelText("Nom"), "X");
    await user.type(screen.getByLabelText("Email"), "alice@test.com");
    await user.type(screen.getByLabelText(/Mot de passe/), "Motdepasse1");
    await user.click(screen.getByRole("button", { name: "Créer le client" }));
    expect(await screen.findByRole("alert")).toHaveTextContent("Cet email est déjà utilisé");
  });

  it("token refusé (401) : retour à la connexion", async () => {
    loggedInAsAdmin();
    mockApi({
      "GET /users?role=client": () => [401, { detail: "Non authentifié" }],
      "GET /vehicles": () => [401, { detail: "Non authentifié" }],
    });
    renderApp("/clients");
    expect(await screen.findByText("Espace administrateur")).toBeInTheDocument();
  });
});

describe("Page Véhicules", () => {
  it("liste les véhicules avec le nom du client et filtre par client", async () => {
    loggedInAsAdmin();
    mockApi({ "GET /users?role=client": () => [200, CLIENTS], "GET /vehicles": () => [200, VEHICLES] });
    renderApp("/vehicles");
    expect(await screen.findByText("Liste des véhicules (3)")).toBeInTheDocument();
    expect(within(screen.getByText("208").closest("tr")).getByText("Bob")).toBeInTheDocument();

    await userEvent.setup().selectOptions(screen.getByLabelText("Filtrer par client"), "3");
    expect(screen.getByText("Liste des véhicules (1)")).toBeInTheDocument();
    expect(screen.queryByText("Dacia")).not.toBeInTheDocument();
  });

  it("crée un véhicule pour le client choisi", async () => {
    loggedInAsAdmin();
    const calls = mockApi({
      "GET /users?role=client": () => [200, CLIENTS],
      "GET /vehicles": () => [200, []],
      "POST /vehicles": (body) => [201, { id: 7, ...body }],
    });
    renderApp("/vehicles");
    const user = userEvent.setup();
    await user.type(await screen.findByLabelText("Nom"), "Clio");
    await user.type(screen.getByLabelText("Plaque"), "777-H-6");
    await user.type(screen.getByLabelText("IMEI du traceur"), "359710000000009");
    await user.type(screen.getByLabelText("Limite km/h (alerte)"), "90");
    await user.selectOptions(screen.getByLabelText("Client"), "3");
    await user.click(screen.getByRole("button", { name: "Ajouter le véhicule" }));

    expect(await screen.findByText(/Véhicule « Clio »/)).toBeInTheDocument();
    expect(calls.find((c) => c.method === "POST").body).toEqual({
      name: "Clio", plate: "777-H-6", imei: "359710000000009", user_id: 3, speed_limit_kmh: 90, supports_listen: false,
    });
  });

  it("refuse un IMEI invalide sans appeler l'API", async () => {
    loggedInAsAdmin();
    const calls = mockApi({ "GET /users?role=client": () => [200, CLIENTS], "GET /vehicles": () => [200, []] });
    renderApp("/vehicles");
    const user = userEvent.setup();
    await user.type(await screen.findByLabelText("Nom"), "Clio");
    await user.type(screen.getByLabelText("Plaque"), "777-H-6");
    await user.type(screen.getByLabelText("IMEI du traceur"), "abc-123");
    await user.selectOptions(screen.getByLabelText("Client"), "2");
    await user.click(screen.getByRole("button", { name: "Ajouter le véhicule" }));
    expect(screen.getByRole("alert")).toHaveTextContent("IMEI invalide");
    expect(calls.some((c) => c.method === "POST")).toBe(false);
  });

  it("sans client : invite à en créer un", async () => {
    loggedInAsAdmin();
    mockApi({ "GET /users?role=client": () => [200, []], "GET /vehicles": () => [200, []] });
    renderApp("/vehicles");
    expect(await screen.findByText(/Créez d'abord un client/)).toBeInTheDocument();
  });
});
