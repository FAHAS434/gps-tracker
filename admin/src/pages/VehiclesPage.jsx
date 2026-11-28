import { useCallback, useEffect, useMemo, useState } from "react";
import { useAuth } from "../auth.jsx";
import Alert from "../components/Alert.jsx";

const EMPTY = { name: "", plate: "", imei: "", user_id: "" };
const IMEI_PATTERN = /^[A-Za-z0-9]{1,20}$/;

export default function VehiclesPage() {
  const { api } = useAuth();
  const [vehicles, setVehicles] = useState([]);
  const [clients, setClients] = useState([]);
  const [filter, setFilter] = useState("");
  const [loading, setLoading] = useState(true);
  const [loadError, setLoadError] = useState("");

  const [form, setForm] = useState(EMPTY);
  const [saving, setSaving] = useState(false);
  const [formError, setFormError] = useState("");
  const [success, setSuccess] = useState("");

  const load = useCallback(async () => {
    setLoading(true);
    setLoadError("");
    try {
      const [v, c] = await Promise.all([api("/vehicles"), api("/users?role=client")]);
      setVehicles(v);
      setClients(c);
    } catch (err) {
      setLoadError(err.message);
    } finally {
      setLoading(false);
    }
  }, [api]);

  useEffect(() => {
    load();
  }, [load]);

  const clientName = useMemo(() => {
    const names = {};
    for (const c of clients) names[c.id] = c.name;
    return names;
  }, [clients]);

  const shown = filter ? vehicles.filter((v) => String(v.user_id) === filter) : vehicles;
  const update = (field) => (e) => setForm({ ...form, [field]: e.target.value });

  async function handleSubmit(event) {
    event.preventDefault();
    setFormError("");
    setSuccess("");
    const imei = form.imei.trim();
    if (!IMEI_PATTERN.test(imei)) {
      setFormError("IMEI invalide : lettres et chiffres uniquement (20 max).");
      return;
    }
    if (!form.user_id) {
      setFormError("Choisissez le client propriétaire.");
      return;
    }
    setSaving(true);
    try {
      const created = await api("/vehicles", {
        method: "POST",
        body: { name: form.name, plate: form.plate, imei, user_id: Number(form.user_id) },
      });
      setVehicles((list) => [...list, created]);
      setForm(EMPTY);
      setSuccess(`Véhicule « ${created.name} » (${created.plate}) ajouté.`);
    } catch (err) {
      setFormError(err.message);
    } finally {
      setSaving(false);
    }
  }

  return (
    <div className="page">
      <h1>Véhicules</h1>

      <section className="card">
        <h2>Nouveau véhicule</h2>
        {clients.length === 0 && !loading ? (
          <p className="muted">Créez d'abord un client dans l'onglet « Clients ».</p>
        ) : (
          <form className="form-grid" onSubmit={handleSubmit}>
            <label>
              Nom
              <input value={form.name} onChange={update("name")} required maxLength={100} placeholder="Dacia Logan" />
            </label>
            <label>
              Plaque
              <input value={form.plate} onChange={update("plate")} required maxLength={20} placeholder="12345-A-1" />
            </label>
            <label>
              IMEI du traceur
              <input value={form.imei} onChange={update("imei")} required maxLength={20} placeholder="359710000000001" />
            </label>
            {/* label séparé (htmlFor) : sinon le nom accessible inclut le texte des options */}
            <div className="field">
              <label htmlFor="vehicle-owner">Client</label>
              <select id="vehicle-owner" value={form.user_id} onChange={update("user_id")} required>
                <option value="">— Choisir —</option>
                {clients.map((c) => (
                  <option key={c.id} value={c.id}>
                    {c.name} ({c.email})
                  </option>
                ))}
              </select>
            </div>
            <button type="submit" className="btn" disabled={saving}>
              {saving ? "Ajout…" : "Ajouter le véhicule"}
            </button>
          </form>
        )}
        <Alert>{formError}</Alert>
        <Alert type="success">{success}</Alert>
      </section>

      <section className="card">
        <div className="card-header">
          <h2>Liste des véhicules ({shown.length})</h2>
          <div className="field inline">
            <label htmlFor="vehicle-filter">Filtrer par client</label>
            <select id="vehicle-filter" value={filter} onChange={(e) => setFilter(e.target.value)}>
              <option value="">Tous</option>
              {clients.map((c) => (
                <option key={c.id} value={c.id}>
                  {c.name}
                </option>
              ))}
            </select>
          </div>
        </div>
        <Alert>{loadError}</Alert>
        {loading ? (
          <p className="muted">Chargement…</p>
        ) : shown.length === 0 ? (
          <p className="muted">Aucun véhicule.</p>
        ) : (
          <table>
            <thead>
              <tr>
                <th>Nom</th>
                <th>Plaque</th>
                <th>IMEI</th>
                <th>Client</th>
              </tr>
            </thead>
            <tbody>
              {shown.map((v) => (
                <tr key={v.id}>
                  <td>{v.name}</td>
                  <td>{v.plate}</td>
                  <td className="mono">{v.imei}</td>
                  <td>{clientName[v.user_id] ?? `#${v.user_id}`}</td>
                </tr>
              ))}
            </tbody>
          </table>
        )}
      </section>
    </div>
  );
}
