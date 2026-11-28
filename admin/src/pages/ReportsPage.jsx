import { useCallback, useEffect, useState } from "react";
import { saveBlob } from "../api.js";
import { useAuth } from "../auth.jsx";
import Alert from "../components/Alert.jsx";

const DAYS = ["dim.", "lun.", "mar.", "mer.", "jeu.", "ven.", "sam."];

/** Mois en cours au format YYYY-MM (heure du navigateur). */
export function currentMonth(now = new Date()) {
  return `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, "0")}`;
}

export function formatKm(value) {
  return `${value.toLocaleString("fr-FR", { minimumFractionDigits: 1, maximumFractionDigits: 1 })} km`;
}

export function formatDuration(minutes) {
  return `${Math.floor(minutes / 60)} h ${String(minutes % 60).padStart(2, "0")}`;
}

function formatDay(iso) {
  const [y, m, d] = iso.split("-").map(Number);
  return `${DAYS[new Date(y, m - 1, d).getDay()]} ${String(d).padStart(2, "0")}/${String(m).padStart(2, "0")}/${y}`;
}

export default function ReportsPage() {
  const { api, download } = useAuth();
  const [vehicles, setVehicles] = useState([]);
  const [vehicleId, setVehicleId] = useState("");
  const [month, setMonth] = useState(currentMonth());
  const [report, setReport] = useState(null);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState("");
  const [exporting, setExporting] = useState(false);

  useEffect(() => {
    api("/vehicles")
      .then((list) => {
        setVehicles(list);
        if (list.length > 0) setVehicleId(String(list[0].id));
      })
      .catch((err) => setError(err.message));
  }, [api]);

  const load = useCallback(async () => {
    if (!vehicleId || !month) return;
    setLoading(true);
    setError("");
    try {
      setReport(await api(`/vehicles/${vehicleId}/reports/daily?month=${month}`));
    } catch (err) {
      setReport(null);
      setError(err.message);
    } finally {
      setLoading(false);
    }
  }, [api, vehicleId, month]);

  useEffect(() => {
    load();
  }, [load]);

  async function exportPdf() {
    setExporting(true);
    setError("");
    try {
      const blob = await download(`/vehicles/${vehicleId}/reports/daily.pdf?month=${month}`);
      const plate = (report?.plate || "vehicule").replace(/[^A-Za-z0-9-]/g, "_");
      saveBlob(blob, `kilometrage-${plate}-${month}.pdf`);
    } catch (err) {
      setError(err.message);
    } finally {
      setExporting(false);
    }
  }

  return (
    <div className="page">
      <h1>Rapports de kilométrage</h1>

      <section className="card">
        <div className="filters">
          <div className="field">
            <label htmlFor="report-vehicle">Véhicule</label>
            <select id="report-vehicle" value={vehicleId} onChange={(e) => setVehicleId(e.target.value)}>
              {vehicles.map((v) => (
                <option key={v.id} value={v.id}>
                  {v.name} ({v.plate})
                </option>
              ))}
            </select>
          </div>
          <label>
            Mois
            <input type="month" value={month} max={currentMonth()} onChange={(e) => setMonth(e.target.value)} />
          </label>
          <button type="button" className="btn" onClick={exportPdf} disabled={!report || exporting}>
            {exporting ? "Export…" : "Exporter en PDF"}
          </button>
        </div>
        <Alert>{error}</Alert>
      </section>

      {vehicles.length === 0 && !error ? (
        <p className="muted">Aucun véhicule.</p>
      ) : loading ? (
        <p className="muted">Chargement…</p>
      ) : report ? (
        <section className="card">
          <h2>
            {report.vehicle_name} ({report.plate}) {report.simulated && <span className="badge">données simulées</span>}
          </h2>
          <div className="totals">
            <div>
              <strong>{formatKm(report.total_km)}</strong>
              <span className="muted">distance du mois</span>
            </div>
            <div>
              <strong>{formatDuration(report.total_driving_minutes)}</strong>
              <span className="muted">temps de conduite</span>
            </div>
          </div>
          <table>
            <thead>
              <tr>
                <th>Date</th>
                <th className="num">Distance</th>
                <th className="num">Conduite</th>
                <th className="num">Vitesse max</th>
              </tr>
            </thead>
            <tbody>
              {report.days.map((d) => (
                <tr key={d.date}>
                  <td>{formatDay(d.date)}</td>
                  <td className="num">{formatKm(d.distance_km)}</td>
                  <td className="num">{formatDuration(d.driving_minutes)}</td>
                  <td className="num">{Math.round(d.max_speed_kmh)} km/h</td>
                </tr>
              ))}
            </tbody>
            <tfoot>
              <tr>
                <td>Total</td>
                <td className="num">{formatKm(report.total_km)}</td>
                <td className="num">{formatDuration(report.total_driving_minutes)}</td>
                <td />
              </tr>
            </tfoot>
          </table>
        </section>
      ) : null}
    </div>
  );
}
