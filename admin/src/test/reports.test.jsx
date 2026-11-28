import { screen, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { describe, expect, it, vi } from "vitest";
import { currentMonth, formatDuration, formatKm } from "../pages/ReportsPage.jsx";
import { loggedInAsAdmin, mockApi } from "./fakeApi.js";
import { renderApp } from "./renderApp.jsx";

const MONTH = currentMonth();
const VEHICLES = [
  { id: 1, name: "Dacia", plate: "12345-A-1", imei: "111", user_id: 2 },
  { id: 2, name: "Kangoo", plate: "23456-B-1", imei: "112", user_id: 2 },
];
const report = (id) => ({
  vehicle_id: id, vehicle_name: VEHICLES[id - 1].name, plate: VEHICLES[id - 1].plate, month: MONTH,
  simulated: true, total_km: 123.4, total_driving_minutes: 185,
  days: [
    { date: `${MONTH}-01`, distance_km: 100.0, driving_minutes: 120, max_speed_kmh: 58.6 },
    { date: `${MONTH}-02`, distance_km: 23.4, driving_minutes: 65, max_speed_kmh: 41.0 },
  ],
});

describe("formats", () => {
  it("km et durées en français", () => {
    expect(formatKm(1234.5)).toMatch(/1\s?234,5 km/);
    expect(formatDuration(185)).toBe("3 h 05");
    expect(currentMonth(new Date(2026, 10, 28))).toBe("2026-11");
  });
});

describe("Page Rapports", () => {
  it("affiche le rapport du mois du 1er véhicule", async () => {
    loggedInAsAdmin();
    mockApi({
      "GET /vehicles": () => [200, VEHICLES],
      [`GET /vehicles/1/reports/daily?month=${MONTH}`]: () => [200, report(1)],
    });
    renderApp("/reports");
    expect(await screen.findByRole("heading", { level: 2, name: /Dacia \(12345-A-1\)/ })).toBeInTheDocument();
    expect(screen.getByText("données simulées")).toBeInTheDocument();
    const rows = screen.getAllByRole("row");
    expect(rows).toHaveLength(4); // en-tête + 2 jours + total
    expect(within(rows[1]).getByText("100,0 km")).toBeInTheDocument();
    expect(within(rows[1]).getByText("59 km/h")).toBeInTheDocument();
    expect(within(rows[3]).getByText("3 h 05")).toBeInTheDocument();
  });

  it("change de véhicule", async () => {
    loggedInAsAdmin();
    const calls = mockApi({
      "GET /vehicles": () => [200, VEHICLES],
      [`GET /vehicles/1/reports/daily?month=${MONTH}`]: () => [200, report(1)],
      [`GET /vehicles/2/reports/daily?month=${MONTH}`]: () => [200, report(2)],
    });
    renderApp("/reports");
    await screen.findByRole("heading", { level: 2, name: /Dacia \(12345-A-1\)/ });
    await userEvent.setup().selectOptions(screen.getByLabelText("Véhicule"), "2");
    expect(await screen.findByRole("heading", { level: 2, name: /Kangoo \(23456-B-1\)/ })).toBeInTheDocument();
    expect(calls.some((c) => c.path === `/vehicles/2/reports/daily?month=${MONTH}`)).toBe(true);
  });

  it("exporte le PDF avec le token et le bon nom de fichier", async () => {
    loggedInAsAdmin();
    const calls = mockApi({
      "GET /vehicles": () => [200, VEHICLES],
      [`GET /vehicles/1/reports/daily?month=${MONTH}`]: () => [200, report(1)],
      [`GET /vehicles/1/reports/daily.pdf?month=${MONTH}`]: () => [200, { pdf: true }],
    });
    URL.createObjectURL = vi.fn(() => "blob:rapport");
    URL.revokeObjectURL = vi.fn();
    const clicks = [];
    vi.spyOn(HTMLAnchorElement.prototype, "click").mockImplementation(function () {
      clicks.push(this.download);
    });
    renderApp("/reports");
    await screen.findByRole("heading", { level: 2, name: /Dacia \(12345-A-1\)/ });
    await userEvent.setup().click(screen.getByRole("button", { name: "Exporter en PDF" }));

    const pdfCall = calls.find((c) => c.path.includes("daily.pdf"));
    expect(pdfCall.headers.Authorization).toBe("Bearer tok-admin");
    expect(URL.createObjectURL).toHaveBeenCalledOnce();
    expect(clicks).toEqual([`kilometrage-12345-A-1-${MONTH}.pdf`]);
  });

  it("affiche l'erreur du serveur", async () => {
    loggedInAsAdmin();
    mockApi({
      "GET /vehicles": () => [200, VEHICLES],
      [`GET /vehicles/1/reports/daily?month=${MONTH}`]: () => [503, { detail: "Serveur Traccar injoignable" }],
    });
    renderApp("/reports");
    expect(await screen.findByRole("alert")).toHaveTextContent("Serveur Traccar injoignable");
    expect(screen.getByRole("button", { name: "Exporter en PDF" })).toBeDisabled();
  });
});
