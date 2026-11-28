import { Navigate, Route, Routes } from "react-router-dom";
import { useAuth } from "./auth.jsx";
import Layout from "./components/Layout.jsx";
import AccountPage from "./pages/AccountPage.jsx";
import ClientsPage from "./pages/ClientsPage.jsx";
import LoginPage from "./pages/LoginPage.jsx";
import ReportsPage from "./pages/ReportsPage.jsx";
import RequestsPage from "./pages/RequestsPage.jsx";
import VehiclesPage from "./pages/VehiclesPage.jsx";

/** Pages protégées : redirige vers /login si pas connecté. */
function RequireAdmin({ children }) {
  const { user } = useAuth();
  return user ? children : <Navigate to="/login" replace />;
}

export default function App() {
  const { user } = useAuth();
  return (
    <Routes>
      <Route path="/login" element={user ? <Navigate to="/clients" replace /> : <LoginPage />} />
      <Route
        element={
          <RequireAdmin>
            <Layout />
          </RequireAdmin>
        }
      >
        <Route path="/clients" element={<ClientsPage />} />
        <Route path="/vehicles" element={<VehiclesPage />} />
        <Route path="/requests" element={<RequestsPage />} />
        <Route path="/reports" element={<ReportsPage />} />
        <Route path="/account" element={<AccountPage />} />
      </Route>
      <Route path="*" element={<Navigate to={user ? "/clients" : "/login"} replace />} />
    </Routes>
  );
}
