import { useCallback, useEffect, useState } from "react";
import { Link } from "react-router-dom";
import { useAuth } from "../auth.jsx";
import Alert from "../components/Alert.jsx";

const STATUS_LABEL = { pending: "En attente", done: "Traitée" };

function formatDate(iso) {
  return new Date(iso).toLocaleString("fr-FR", { dateStyle: "short", timeStyle: "short" });
}

/** Lien vers la création du véhicule, formulaire pré-rempli. */
export function createVehicleLink(req) {
  const params = new URLSearchParams({ name: `${req.brand} ${req.model}`, plate: req.plate, user_id: String(req.user_id) });
  return `/vehicles?${params.toString()}`;
}

export default function RequestsPage() {
  const { api } = useAuth();
  const [requests, setRequests] = useState([]);
  const [filter, setFilter] = useState("pending");
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");
  const [success, setSuccess] = useState("");
  const [busyId, setBusyId] = useState(null);

  const load = useCallback(async () => {
    setLoading(true);
    setError("");
    try {
      setRequests(await api(filter === "all" ? "/vehicle-requests" : `/vehicle-requests?status=${filter}`));
    } catch (err) {
      setError(err.message);
    } finally {
      setLoading(false);
    }
  }, [api, filter]);

  useEffect(() => {
    load();
  }, [load]);

  async function markDone(req) {
    setBusyId(req.id);
    setError("");
    setSuccess("");
    try {
      const updated = await api(`/vehicle-requests/${req.id}/done`, { method: "POST" });
      setRequests((list) =>
        filter === "pending" ? list.filter((r) => r.id !== req.id) : list.map((r) => (r.id === req.id ? updated : r)),
      );
      setSuccess(`Demande n° ${req.id} (${req.plate}) marquée comme traitée.`);
    } catch (err) {
      setError(err.message);
    } finally {
      setBusyId(null);
    }
  }

  return (
    <div className="page">
      <h1>Demandes d'ajout de véhicule</h1>
      <section className="card">
        <div className="card-header">
          <h2>
            {filter === "pending" ? "En attente" : filter === "done" ? "Traitées" : "Toutes"} ({requests.length})
          </h2>
          <div className="field inline">
            <label htmlFor="request-filter">Afficher</label>
            <select id="request-filter" value={filter} onChange={(e) => setFilter(e.target.value)}>
              <option value="pending">En attente</option>
              <option value="done">Traitées</option>
              <option value="all">Toutes</option>
            </select>
          </div>
        </div>
        <Alert>{error}</Alert>
        <Alert type="success">{success}</Alert>
        {loading ? (
          <p className="muted">Chargement…</p>
        ) : requests.length === 0 ? (
          <p className="muted">Aucune demande.</p>
        ) : (
          <table>
            <thead>
              <tr>
                <th>N°</th>
                <th>Date</th>
                <th>Client</th>
                <th>Véhicule</th>
                <th>Immatriculation</th>
                <th>Statut</th>
                <th className="actions">Actions</th>
              </tr>
            </thead>
            <tbody>
              {requests.map((r) => (
                <tr key={r.id}>
                  <td>{r.id}</td>
                  <td>{formatDate(r.created_at)}</td>
                  <td>
                    {r.user_name}
                    <br />
                    <span className="muted">{r.user_email}</span>
                  </td>
                  <td>
                    {r.brand} {r.model}
                  </td>
                  <td className="mono">{r.plate}</td>
                  <td>
                    <span className={`badge ${r.status === "done" ? "badge-done" : ""}`}>{STATUS_LABEL[r.status]}</span>
                  </td>
                  <td className="actions">
                    <div className="row-actions">
                      <Link className="btn btn-small btn-secondary" to={createVehicleLink(r)}>
                        Créer le véhicule
                      </Link>
                      {r.status === "pending" && (
                        <button type="button" className="btn btn-small" disabled={busyId === r.id}
                          onClick={() => markDone(r)} aria-label={`Marquer la demande ${r.id} comme traitée`}>
                          {busyId === r.id ? "…" : "Marquer comme traitée"}
                        </button>
                      )}
                    </div>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        )}
      </section>
    </div>
  );
}
