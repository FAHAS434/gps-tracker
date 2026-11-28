import { useCallback, useEffect, useMemo, useState } from "react";
import { useSearchParams } from "react-router-dom";
import { useAuth } from "../auth.jsx";
import Alert from "../components/Alert.jsx";
import RowActions from "../components/RowActions.jsx";

const EMPTY = { name: "", plate: "", imei: "", user_id: "", speed_limit_kmh: "", supports_listen: false };

/** "" -> null (pas d'alerte), "90" -> 90. Renvoie undefined si invalide. */
function parseLimit(value) {
  const text = String(value ?? "").trim();
  if (text === "") return null;
  const n = Number(text);
  return Number.isInteger(n) && n >= 10 && n <= 250 ? n : undefined;
}
const IMEI_PATTERN = /^[A-Za-z0-9]{1,20}$/;

export default function VehiclesPage() {
  const { api } = useAuth();
  const [vehicles, setVehicles] = useState([]);
  const [clients, setClients] = useState([]);
  const [filter, setFilter] = useState("");
  const [loading, setLoading] = useState(true);
  const [loadError, setLoadError] = useState("");

  // Pré-remplissage depuis une demande client (/vehicles?name=...&plate=...&user_id=...)
  const [searchParams] = useSearchParams();
  const [form, setForm] = useState(() => ({
    ...EMPTY,
    name: searchParams.get("name") ?? "",
    plate: searchParams.get("plate") ?? "",
    user_id: searchParams.get("user_id") ?? "",
  }));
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

  // ---------- Modifier / supprimer ----------
  const [editId, setEditId] = useState(null);
  const [edit, setEdit] = useState(EMPTY);
  const [busyId, setBusyId] = useState(null);
  const [listError, setListError] = useState("");
  const [listSuccess, setListSuccess] = useState("");

  function startEdit(v) {
    setEditId(v.id);
    setEdit({ name: v.name, plate: v.plate, imei: v.imei, user_id: String(v.user_id),
      speed_limit_kmh: v.speed_limit_kmh ?? "", supports_listen: !!v.supports_listen });
    setListError("");
    setListSuccess("");
  }

  async function saveEdit(v) {
    setListError("");
    setListSuccess("");
    const imei = edit.imei.trim();
    if (!IMEI_PATTERN.test(imei)) {
      setListError("IMEI invalide : lettres et chiffres uniquement (20 max).");
      return;
    }
    if (!edit.name.trim() || !edit.plate.trim()) {
      setListError("Le nom et la plaque sont obligatoires.");
      return;
    }
    const limit = parseLimit(edit.speed_limit_kmh);
    if (limit === undefined) {
      setListError("Limite de vitesse : nombre entier entre 10 et 250 km/h (ou vide).");
      return;
    }
    const body = {};
    if (limit !== (v.speed_limit_kmh ?? null)) body.speed_limit_kmh = limit;
    if (edit.supports_listen !== !!v.supports_listen) body.supports_listen = edit.supports_listen;
    if (edit.name.trim() !== v.name) body.name = edit.name;
    if (edit.plate.trim() !== v.plate) body.plate = edit.plate;
    if (imei !== v.imei) body.imei = imei;
    if (Number(edit.user_id) !== v.user_id) body.user_id = Number(edit.user_id);
    if (Object.keys(body).length === 0) {
      setEditId(null);
      return;
    }
    setBusyId(v.id);
    try {
      const updated = await api(`/vehicles/${v.id}`, { method: "PATCH", body });
      setVehicles((list) => list.map((x) => (x.id === v.id ? updated : x)));
      setEditId(null);
      setListSuccess(`Véhicule « ${updated.name} » modifié.`);
    } catch (err) {
      setListError(err.message);
    } finally {
      setBusyId(null);
    }
  }

  async function remove(v) {
    const message = `Supprimer le véhicule « ${v.name} » (${v.plate}) ?\n\nCette action est définitive.`;
    if (!window.confirm(message)) return;
    setListError("");
    setListSuccess("");
    setBusyId(v.id);
    try {
      await api(`/vehicles/${v.id}`, { method: "DELETE" });
      setVehicles((list) => list.filter((x) => x.id !== v.id));
      setListSuccess(`Véhicule « ${v.name} » supprimé.`);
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
    const imei = form.imei.trim();
    if (!IMEI_PATTERN.test(imei)) {
      setFormError("IMEI invalide : lettres et chiffres uniquement (20 max).");
      return;
    }
    if (!form.user_id) {
      setFormError("Choisissez le client propriétaire.");
      return;
    }
    const limit = parseLimit(form.speed_limit_kmh);
    if (limit === undefined) {
      setFormError("Limite de vitesse : nombre entier entre 10 et 250 km/h (ou vide).");
      return;
    }
    setSaving(true);
    try {
      const created = await api("/vehicles", {
        method: "POST",
        body: { name: form.name, plate: form.plate, imei, user_id: Number(form.user_id), speed_limit_kmh: limit,
          supports_listen: form.supports_listen },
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
            <label>
              Limite km/h (alerte)
              <input type="number" min={10} max={250} value={form.speed_limit_kmh}
                onChange={update("speed_limit_kmh")} placeholder="ex. 90" />
            </label>
            <label className="checkbox">
              <input type="checkbox" checked={form.supports_listen}
                onChange={(e) => setForm({ ...form, supports_listen: e.target.checked })} />
              Le boîtier supporte l'écoute à distance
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
        <Alert>{listError}</Alert>
        <Alert type="success">{listSuccess}</Alert>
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
                <th className="num">Limite</th>
                <th>Écoute</th>
                <th className="actions">Actions</th>
              </tr>
            </thead>
            <tbody>
              {shown.map((v) =>
                editId === v.id ? (
                  <tr key={v.id} className="editing">
                    <td>
                      <input aria-label="Nom du véhicule" value={edit.name} maxLength={100}
                        onChange={(e) => setEdit({ ...edit, name: e.target.value })} />
                    </td>
                    <td>
                      <input aria-label="Plaque du véhicule" value={edit.plate} maxLength={20}
                        onChange={(e) => setEdit({ ...edit, plate: e.target.value })} />
                    </td>
                    <td>
                      <input aria-label="IMEI du véhicule" value={edit.imei} maxLength={20} className="mono"
                        onChange={(e) => setEdit({ ...edit, imei: e.target.value })} />
                    </td>
                    <td>
                      <select aria-label="Client du véhicule" value={edit.user_id}
                        onChange={(e) => setEdit({ ...edit, user_id: e.target.value })}>
                        {clients.map((c) => (
                          <option key={c.id} value={c.id}>
                            {c.name}
                          </option>
                        ))}
                      </select>
                    </td>
                    <td>
                      <input aria-label="Limite de vitesse du véhicule" type="number" min={10} max={250}
                        value={edit.speed_limit_kmh} placeholder="—"
                        onChange={(e) => setEdit({ ...edit, speed_limit_kmh: e.target.value })} />
                    </td>
                    <td>
                      <input aria-label="Le boîtier supporte l'écoute" type="checkbox" checked={edit.supports_listen}
                        onChange={(e) => setEdit({ ...edit, supports_listen: e.target.checked })} />
                    </td>
                    <td className="actions">
                      <RowActions editing busy={busyId === v.id}
                        onSave={() => saveEdit(v)} onCancel={() => setEditId(null)} />
                    </td>
                  </tr>
                ) : (
                  <tr key={v.id}>
                    <td>{v.name}</td>
                    <td>{v.plate}</td>
                    <td className="mono">{v.imei}</td>
                    <td>{clientName[v.user_id] ?? `#${v.user_id}`}</td>
                    <td className="num">{v.speed_limit_kmh ? `${v.speed_limit_kmh} km/h` : "—"}</td>
                    <td>{v.supports_listen ? "Oui" : "—"}</td>
                    <td className="actions">
                      <RowActions label={`${v.name} ${v.plate}`} busy={busyId === v.id}
                        onEdit={() => startEdit(v)} onDelete={() => remove(v)} />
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
