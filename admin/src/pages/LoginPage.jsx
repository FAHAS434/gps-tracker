import { useState } from "react";
import { useAuth } from "../auth.jsx";
import Alert from "../components/Alert.jsx";
import Logo from "../components/Logo.jsx";

export default function LoginPage() {
  const { login } = useAuth();
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [error, setError] = useState("");
  const [loading, setLoading] = useState(false);

  async function handleSubmit(event) {
    event.preventDefault();
    setError("");
    setLoading(true);
    try {
      await login(email, password);
      // la redirection vers /clients est faite par App (user devient non nul)
    } catch (err) {
      setError(err.status === 401 ? "Email ou mot de passe incorrect." : err.message);
      setLoading(false);
    }
  }

  return (
    <div className="login-page">
      <form className="card login-card" onSubmit={handleSubmit}>
        <div className="login-brand">
          <Logo size={88} />
          <h1>GPS Tracker</h1>
          <p className="login-by">par Fahmi Accessoires</p>
        </div>
        <p className="muted">Espace administrateur</p>

        <label>
          Email
          <input
            type="email"
            autoComplete="username"
            value={email}
            onChange={(e) => setEmail(e.target.value)}
            required
          />
        </label>
        <label>
          Mot de passe
          <input
            type="password"
            autoComplete="current-password"
            value={password}
            onChange={(e) => setPassword(e.target.value)}
            required
          />
        </label>

        <Alert>{error}</Alert>

        <button type="submit" className="btn" disabled={loading}>
          {loading ? "Connexion…" : "Se connecter"}
        </button>
      </form>
    </div>
  );
}
