import { useCallback, useEffect, useState } from "react";
import { useAuth } from "../auth.jsx";
import Alert from "../components/Alert.jsx";
import RowActions from "../components/RowActions.jsx";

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

  // ---------- Modifier / supprimer ----------
  const [editId, setEditId] = useState(null);
  const [edit, setEdit] = useState({ name: "", email: "", password: "" });
  const [busyId, setBusyId] = useState(null);
  const [listError, setListError] = useState("");
  const [listSuccess, setListSuccess] = useState("");

  function startEdit(c) {
    setEditId(c.id);
    setEdit({ name: c.name, email: c.email, password: "" });
    setListError("");
    setListSuccess("");
  }

  async function saveEdit(c) {
    setListError("");
    setListSuccess("");
    if (edit.password && edit.password.length < 8) {
      setListError("Le nouveau mot de passe doit contenir au moins 8 caractères.");
      return;
    }
    const body = {};
    if (edit.name.trim() !== c.name) body.name = edit.name;
    if (edit.email.trim().toLowerCase() !== c.email) body.email = edit.email.trim();
    if (edit.password) body.password = edit.password;
    if (Object.keys(body).length === 0) {
      setEditId(null);
      return;
    }
    setBusyId(c.id);
    try {
      const updated = await api(`/users/${c.id}`, { method: "PATCH", body });
      setClients((list) => list.map((x) => (x.id === c.id ? updated : x)));
      setEditId(null);
      setListSuccess(`Client « ${updated.name} » modifié${body.password ? " (nouveau mot de passe enregistré)" : ""}.`);
    } catch (err) {
      setListError(err.message);
    } finally {
      setBusyId(null);
    }
  }

  async function remove(c) {
    const n = vehicleCount[c.id] || 0;
    const message =
      `Supprimer le client « ${c.name} » (${c.email}) ?\n\n` +
      (n > 0 ? `Ses ${n} véhicule(s) seront aussi supprimés.\n` : "") +
      "Cette action est définitive.";
    if (!window.confirm(message)) return;
    setListError("");
    setListSuccess("");
    setBusyId(c.id);
    try {
      await api(`/users/${c.id}`, { method: "DELETE" });
      setClients((list) => list.filter((x) => x.id !== c.id));
      setListSuccess(`Client « ${c.name} » supprimé${n > 0 ? ` avec ses ${n} véhicule(s)` : ""}.`);
    } catch (err) {
      setListError(err.message);
    } finally {
      setBusyId(null);
    }
  }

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
        <Alert>{listError}</Alert>
        <Alert type="success">{listSuccess}</Alert>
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
                <th className="actions">Actions</th>
              </tr>
            </thead>
            <tbody>
              {clients.map((c) =>
                editId === c.id ? (
                  <tr key={c.id} className="editing">
                    <td>
                      <input aria-label="Nom du client" value={edit.name}
                        onChange={(e) => setEdit({ ...edit, name: e.target.value })} maxLength={100} />
                    </td>
                    <td>
                      <input aria-label="Email du client" type="email" value={edit.email}
                        onChange={(e) => setEdit({ ...edit, email: e.target.value })} />
                      <input aria-label="Nouveau mot de passe (facultatif)" type="password" autoComplete="new-password"
                        placeholder="Nouveau mot de passe (facultatif)" value={edit.password}
                        onChange={(e) => setEdit({ ...edit, password: e.target.value })} className="mt" />
                    </td>
                    <td className="num">{vehicleCount[c.id] || 0}</td>
                    <td className="actions">
                      <RowActions editing busy={busyId === c.id}
                        onSave={() => saveEdit(c)} onCancel={() => setEditId(null)} />
                    </td>
                  </tr>
                ) : (
                  <tr key={c.id}>
                    <td>{c.name}</td>
                    <td>{c.email}</td>
                    <td className="num">{vehicleCount[c.id] || 0}</td>
                    <td className="actions">
                      <RowActions label={c.name} busy={busyId === c.id}
                        onEdit={() => startEdit(c)} onDelete={() => remove(c)} />
                    </td>
                  </tr>
                ),
              )}
            </tbody>
          </table>
        )}
      </section>
    </div>
  );
}
