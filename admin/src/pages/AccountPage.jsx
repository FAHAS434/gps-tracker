import { useState } from "react";
import { useAuth } from "../auth.jsx";
import Alert from "../components/Alert.jsx";

const EMPTY = { current: "", next: "", confirm: "" };

/** Règles identiques au serveur (8 caractères min., 72 octets max.). */
export function validatePassword({ current, next, confirm }) {
  if (!current) return "Saisissez votre mot de passe actuel.";
  if (next.length < 8) return "Le nouveau mot de passe doit contenir au moins 8 caractères.";
  if (new TextEncoder().encode(next).length > 72) return "Mot de passe trop long.";
  if (next !== confirm) return "Les deux nouveaux mots de passe ne sont pas identiques.";
  if (next === current) return "Le nouveau mot de passe doit être différent de l'actuel.";
  return "";
}

export default function AccountPage() {
  const { user, api } = useAuth();
  const [form, setForm] = useState(EMPTY);
  const [error, setError] = useState("");
  const [success, setSuccess] = useState("");
  const [saving, setSaving] = useState(false);

  const update = (field) => (e) => setForm({ ...form, [field]: e.target.value });

  async function handleSubmit(event) {
    event.preventDefault();
    setError("");
    setSuccess("");
    const problem = validatePassword(form);
    if (problem) {
      setError(problem);
      return;
    }
    setSaving(true);
    try {
      await api("/auth/change-password", {
        method: "POST",
        body: { current_password: form.current, new_password: form.next },
      });
      setForm(EMPTY);
      setSuccess("Mot de passe modifié. Utilisez-le à la prochaine connexion.");
    } catch (err) {
      setError(err.message);
    } finally {
      setSaving(false);
    }
  }

  return (
    <div className="page">
      <h1>Mon compte</h1>

      <section className="card">
        <h2>Informations</h2>
        <p><strong>{user.name}</strong></p>
        <p className="muted">{user.email} · Administrateur</p>
      </section>

      <section className="card narrow">
        <h2>Changer le mot de passe</h2>
        <form className="stack" onSubmit={handleSubmit}>
          <label>
            Mot de passe actuel
            <input type="password" autoComplete="current-password" value={form.current}
              onChange={update("current")} required />
          </label>
          <label>
            Nouveau mot de passe (8 caractères min.)
            <input type="password" autoComplete="new-password" value={form.next}
              onChange={update("next")} required />
          </label>
          <label>
            Confirmer le nouveau mot de passe
            <input type="password" autoComplete="new-password" value={form.confirm}
              onChange={update("confirm")} required />
          </label>
          <button type="submit" className="btn" disabled={saving}>
            {saving ? "Enregistrement…" : "Enregistrer"}
          </button>
        </form>
        <Alert>{error}</Alert>
        <Alert type="success">{success}</Alert>
      </section>
    </div>
  );
}
