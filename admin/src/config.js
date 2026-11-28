// Adresse de l'API : variable VITE_API_URL du fichier .env (sinon localhost:8000)
export const API_URL = (import.meta.env.VITE_API_URL || "http://localhost:8000").replace(/\/+$/, "");
