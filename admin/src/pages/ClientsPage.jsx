import { useCallback, useEffect, useState } from "react";
import { useAuth } from "../auth.jsx";
import Alert from "../components/Alert.jsx";

const EMPTY = { name: "", email: "", password: "" };

export default function ClientsPage() {
  const { api } = useAuth();
  const [clients, setClients] = useState([]);
  const [vehicleCount, setVehicleCount] = useState({});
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
      const [users, vehicles] = await Promise.all([api("/users?role=client"), api("/vehicles")]);
      const counts = {};
      for (const v of vehicles) counts[v.user_id] = (counts[v.user_id] || 0) + 1;
      setClients(users);
      setVehicleCount(counts);
    } catch (err) {
      setLoadError(err.message);
    } finally {
      setLoading(false);
    }
  }, [api]);

  useEffect(() => {
    load();
  }, [load]);

  const update = (field) => (e) => setForm({ ...form, [field]: e.target.value });

  async function handleSubmit(event) {
    event.preventDefault();
    setFormError("");
    setSuccess("");
    if (form.password.length < 8) {
      setFormError("Le mot de passe doit contenir au moins 8 caractères.");
      return;
    }
    setSaving(true);
    try {
      const created = await api("/users", { method: "POST", body: { ...form, role: "client" } });
      setClients((list) => [...list, created]);
      setForm(EMPTY);
      setSuccess(`Client « ${created.name} » créé. Il peut se connecter avec ${created.email}.`);
    } catch (err) {
      setFormError(err.message);
    } finally {
      setSaving(false);
    }
  }

  return (
    <div className="page">
      <h1>Clients</h1>

      <section className="card">
        <h2>Nouveau client</h2>
        <form className="form-grid" onSubmit={handleSubmit}>
          <label>
            Nom
            <input value={form.name} onChange={update("name")} required maxLength={100} />
          </label>
          <label>
            Email
            <input type="email" value={form.email} onChange={update("email")} required />
          </label>
          <label>
            Mot de passe (8 caractères min.)
            <input
              type="password"
              autoComplete="new-password"
              value={form.password}
              onChange={update("password")}
              required
            />
          </label>
          <button type="submit" className="btn" disabled={saving}>
            {saving ? "Création…" : "Créer le client"}
          </button>
        </form>
        <Alert>{formError}</Alert>
        <Alert type="success">{success}</Alert>
      </section>

      <section className="card">
        <h2>Liste des clients ({clients.length})</h2>
        <Alert>{loadError}</Alert>
        {loading ? (
          <p className="muted">Chargement…</p>
        ) : clients.length === 0 ? (
          <p className="muted">Aucun client pour le moment.</p>
        ) : (
          <table>
            <thead>
              <tr>
                <th>Nom</th>
                <th>Email</th>
                <th className="num">Véhicules</th>
              </tr>
            </thead>
            <tbody>
              {clients.map((c) => (
                <tr key={c.id}>
                  <td>{c.name}</td>
                  <td>{c.email}</td>
                  <td className="num">{vehicleCount[c.id] || 0}</td>
                </tr>
              ))}
            </tbody>
          </table>
        )}
      </section>
    </div>
  );
}
