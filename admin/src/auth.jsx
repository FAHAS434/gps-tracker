import { createContext, useCallback, useContext, useMemo, useState } from "react";
import { apiFetch, apiFetchBlob, ApiError } from "./api.js";

const STORAGE_KEY = "gps_admin_session";
const AuthContext = createContext(null);

/** Session enregistrée dans le navigateur, ou null si absente / expirée. */
function loadSession() {
  try {
    const session = JSON.parse(localStorage.getItem(STORAGE_KEY));
    if (session?.token && session.expiresAt > Date.now() && session.user?.role === "admin") {
      return session;
    }
  } catch {
    /* session illisible : on l'ignore */
  }
  localStorage.removeItem(STORAGE_KEY);
  return null;
}

export function AuthProvider({ children }) {
  const [session, setSession] = useState(loadSession);

  const logout = useCallback(() => {
    localStorage.removeItem(STORAGE_KEY);
    setSession(null);
  }, []);

  /** Connexion : réservée aux comptes admin. */
  const login = useCallback(async (email, password) => {
    const tokenData = await apiFetch("/auth/login", {
      method: "POST",
      body: { email: email.trim().toLowerCase(), password },
    });
    const user = await apiFetch("/auth/me", { token: tokenData.access_token });
    if (user.role !== "admin") {
      throw new ApiError(403, "Accès réservé aux administrateurs.");
    }
    const newSession = {
      token: tokenData.access_token,
      // marge de 30 s pour ne pas utiliser un token sur le point d'expirer
      expiresAt: Date.now() + tokenData.expires_in * 1000 - 30_000,
      user,
    };
    localStorage.setItem(STORAGE_KEY, JSON.stringify(newSession));
    setSession(newSession);
  }, []);

  /** Appel API authentifié. Si le token est refusé (401), déconnexion. */
  const api = useCallback(
    async (path, options = {}) => {
      if (!session || session.expiresAt <= Date.now()) {
        logout();
        throw new ApiError(401, "Session expirée, reconnectez-vous.");
      }
      try {
        return await apiFetch(path, { ...options, token: session.token });
      } catch (error) {
        if (error.status === 401) logout();
        throw error;
      }
    },
    [session, logout],
  );

  /** Téléchargement authentifié (PDF...). Si le token est refusé (401), déconnexion. */
  const download = useCallback(
    async (path) => {
      if (!session || session.expiresAt <= Date.now()) {
        logout();
        throw new ApiError(401, "Session expirée, reconnectez-vous.");
      }
      try {
        return await apiFetchBlob(path, { token: session.token });
      } catch (error) {
        if (error.status === 401) logout();
        throw error;
      }
    },
    [session, logout],
  );

  const value = useMemo(
    () => ({ user: session?.user ?? null, login, logout, api, download }),
    [session, login, logout, api, download],
  );
  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth() {
  const ctx = useContext(AuthContext);
  if (!ctx) throw new Error("useAuth doit être utilisé dans <AuthProvider>");
  return ctx;
}
