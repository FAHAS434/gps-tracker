import { API_URL } from "./config.js";

/** Erreur renvoyée par l'API, avec le code HTTP et un message lisible. */
export class ApiError extends Error {
  constructor(status, message) {
    super(message);
    this.status = status;
  }
}

/**
 * Transforme le "detail" de FastAPI en message lisible.
 * - string : {"detail": "Email ou mot de passe incorrect"}
 * - liste (erreurs 422 de validation) : [{"loc": ["body","email"], "msg": "..."}]
 */
export function errorMessage(detail, status) {
  if (typeof detail === "string") return detail;
  if (Array.isArray(detail) && detail.length > 0) {
    return detail
      .map((e) => {
        const field = Array.isArray(e.loc) ? e.loc[e.loc.length - 1] : "";
        return field ? `${field} : ${e.msg}` : e.msg;
      })
      .join(" · ");
  }
  return `Erreur du serveur (code ${status})`;
}

/** Appel à l'API. Lance ApiError si la réponse n'est pas 2xx. */
export async function apiFetch(path, { method = "GET", body, token } = {}) {
  const headers = {};
  if (body !== undefined) headers["Content-Type"] = "application/json";
  if (token) headers.Authorization = `Bearer ${token}`;

  let response;
  try {
    response = await fetch(`${API_URL}${path}`, {
      method,
      headers,
      body: body === undefined ? undefined : JSON.stringify(body),
    });
  } catch {
    throw new ApiError(0, `Impossible de joindre l'API (${API_URL}). Le backend est-il lancé ?`);
  }

  if (response.status === 204) return null;
  const data = await response.json().catch(() => null);
  if (!response.ok) {
    throw new ApiError(response.status, errorMessage(data?.detail, response.status));
  }
  return data;
}

/** Télécharge un fichier protégé (ex. PDF) : renvoie un Blob. Lance ApiError sinon. */
export async function apiFetchBlob(path, { token } = {}) {
  let response;
  try {
    response = await fetch(`${API_URL}${path}`, {
      headers: token ? { Authorization: `Bearer ${token}` } : {},
    });
  } catch {
    throw new ApiError(0, `Impossible de joindre l'API (${API_URL}). Le backend est-il lancé ?`);
  }
  if (!response.ok) {
    const data = await response.json().catch(() => null);
    throw new ApiError(response.status, errorMessage(data?.detail, response.status));
  }
  return response.blob();
}

/** Propose le fichier au téléchargement dans le navigateur. */
export function saveBlob(blob, filename) {
  const url = URL.createObjectURL(blob);
  const link = document.createElement("a");
  link.href = url;
  link.download = filename;
  document.body.appendChild(link);
  link.click();
  link.remove();
  setTimeout(() => URL.revokeObjectURL(url), 1000);
}
