import { screen, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { describe, expect, it } from "vitest";
import { createVehicleLink } from "../pages/RequestsPage.jsx";
import { loggedInAsAdmin, mockApi } from "./fakeApi.js";
import { renderApp } from "./renderApp.jsx";

const REQS = [
  { id: 2, user_id: 3, user_name: "Bob", user_email: "bob@test.com", brand: "Renault", model: "Clio",
    plate: "777-H-6", status: "pending", created_at: "2026-11-28T10:00:00Z", handled_at: null },
  { id: 1, user_id: 2, user_name: "Alice", user_email: "alice@test.com", brand: "Dacia", model: "Logan",
    plate: "12345-A-1", status: "pending", created_at: "2026-11-27T09:00:00Z", handled_at: null },
];

describe("Page Demandes", () => {
  it("liste les demandes en attente (accessible depuis le menu)", async () => {
    loggedInAsAdmin();
    mockApi({
      "GET /users?role=client": () => [200, []], "GET /vehicles": () => [200, []],
      "GET /vehicle-requests?status=pending": () => [200, REQS],
    });
    renderApp("/clients");
    await userEvent.setup().click(screen.getByRole("link", { name: "Demandes" }));
    expect(await screen.findByText("En attente (2)")).toBeInTheDocument();
    const row = screen.getByText("777-H-6").closest("tr");
    expect(within(row).getByText("Renault Clio")).toBeInTheDocument();
    expect(within(row).getByText("bob@test.com")).toBeInTheDocument();
  });

  it("marque une demande comme traitée", async () => {
    loggedInAsAdmin();
    const calls = mockApi({
      "GET /vehicle-requests?status=pending": () => [200, REQS],
      "POST /vehicle-requests/2/done": () => [200, { ...REQS[0], status: "done", handled_at: "2026-11-28T11:00:00Z" }],
    });
    renderApp("/requests");
    await userEvent.setup().click(await screen.findByRole("button", { name: "Marquer la demande 2 comme traitée" }));
    expect(await screen.findByText("Demande n° 2 (777-H-6) marquée comme traitée.")).toBeInTheDocument();
    expect(screen.queryByText("777-H-6")).not.toBeInTheDocument();   // disparaît des "en attente"
    expect(screen.getByText("En attente (1)")).toBeInTheDocument();
    expect(calls.some((c) => c.method === "POST" && c.path === "/vehicle-requests/2/done")).toBe(true);
  });

  it("filtre : toutes les demandes, statut affiché", async () => {
    loggedInAsAdmin();
    mockApi({
      "GET /vehicle-requests?status=pending": () => [200, []],
      "GET /vehicle-requests": () => [200, [{ ...REQS[0], status: "done" }, REQS[1]]],
    });
    renderApp("/requests");
    expect(await screen.findByText("Aucune demande.")).toBeInTheDocument();
    await userEvent.setup().selectOptions(screen.getByLabelText("Afficher"), "all");
    expect(await screen.findByText("Toutes (2)")).toBeInTheDocument();
    const done = screen.getByText("777-H-6").closest("tr");
    expect(within(done).getByText("Traitée")).toBeInTheDocument();
    expect(within(done).queryByRole("button", { name: /Marquer/ })).not.toBeInTheDocument();
  });

  it("« Créer le véhicule » pré-remplit le formulaire des véhicules", async () => {
    expect(createVehicleLink(REQS[0])).toBe("/vehicles?name=Renault+Clio&plate=777-H-6&user_id=3");
    loggedInAsAdmin();
    mockApi({
      "GET /vehicle-requests?status=pending": () => [200, REQS],
      "GET /vehicles": () => [200, []],
      "GET /users?role=client": () => [200, [{ id: 3, name: "Bob", email: "bob@test.com", role: "client" }]],
    });
    renderApp("/requests");
    const row = (await screen.findByText("777-H-6")).closest("tr");
    await userEvent.setup().click(within(row).getByRole("link", { name: "Créer le véhicule" }));
    expect(await screen.findByLabelText("Nom")).toHaveValue("Renault Clio");
    expect(screen.getByLabelText("Plaque")).toHaveValue("777-H-6");
    expect(screen.getByLabelText("Client", { exact: true })).toHaveValue("3");
  });
});
