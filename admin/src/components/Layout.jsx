import { NavLink, Outlet } from "react-router-dom";
import { useAuth } from "../auth.jsx";
import Logo from "./Logo.jsx";

export default function Layout() {
  const { user, logout } = useAuth();
  return (
    <div className="layout">
      <header className="topbar">
        <span className="brand">
          <Logo size={34} />
          <span>
            GPS Tracker · Admin
            <small>par Fahmi Accessoires</small>
          </span>
        </span>
        <nav>
          <NavLink to="/clients">Clients</NavLink>
          <NavLink to="/vehicles">Véhicules</NavLink>
          <NavLink to="/requests">Demandes</NavLink>
          <NavLink to="/reports">Rapports</NavLink>
          <NavLink to="/account">Mon compte</NavLink>
        </nav>
        <div className="topbar-user">
          <span>{user.name}</span>
          <button type="button" className="btn-link" onClick={logout}>
            Se déconnecter
          </button>
        </div>
      </header>
      <main className="content">
        <Outlet />
      </main>
    </div>
  );
}
