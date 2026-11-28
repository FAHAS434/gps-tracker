/** Boutons d'une ligne de tableau : Modifier / Supprimer, ou Enregistrer / Annuler en édition. */
export default function RowActions({ editing, busy, label, onEdit, onDelete, onSave, onCancel }) {
  if (editing) {
    return (
      <div className="row-actions">
        <button type="button" className="btn btn-small" onClick={onSave} disabled={busy}>
          {busy ? "…" : "Enregistrer"}
        </button>
        <button type="button" className="btn btn-small btn-secondary" onClick={onCancel} disabled={busy}>
          Annuler
        </button>
      </div>
    );
  }
  return (
    <div className="row-actions">
      <button type="button" className="btn btn-small btn-secondary" onClick={onEdit} aria-label={`Modifier ${label}`}>
        Modifier
      </button>
      <button type="button" className="btn btn-small btn-danger" onClick={onDelete} disabled={busy} aria-label={`Supprimer ${label}`}>
        Supprimer
      </button>
    </div>
  );
}
