from tests.conftest import PASSWORD


def test_login_ok(client, data):
    r = client.post("/auth/login", json={"email": "admin@test.com", "password": PASSWORD})
    assert r.status_code == 200
    assert r.json()["token_type"] == "bearer"


def test_login_wrong_password(client, data):
    r = client.post("/auth/login", json={"email": "admin@test.com", "password": "faux"})
    assert r.status_code == 401


def test_login_unknown_email(client, data):
    r = client.post("/auth/login", json={"email": "nobody@test.com", "password": PASSWORD})
    assert r.status_code == 401


def test_me(client, data, alice_h):
    r = client.get("/auth/me", headers=alice_h)
    assert r.status_code == 200
    assert r.json()["email"] == "alice@test.com"
    assert "password_hash" not in r.json()


def test_me_without_token(client, data):
    assert client.get("/auth/me").status_code == 401


def test_me_with_bad_token(client, data):
    assert client.get("/auth/me", headers={"Authorization": "Bearer abc.def.ghi"}).status_code == 401


# ---------- Durée du token selon le rôle ----------

import time  # noqa: E402

import jwt  # noqa: E402

from app.config import settings  # noqa: E402


def _login(client, email):
    r = client.post("/auth/login", json={"email": email, "password": PASSWORD})
    assert r.status_code == 200
    body = r.json()
    claims = jwt.decode(body["access_token"], settings.jwt_secret_key, algorithms=[settings.jwt_algorithm])
    return body, claims


def test_admin_token_lasts_60_minutes(client, data):
    body, claims = _login(client, "admin@test.com")
    assert body["expires_in"] == 60 * 60
    assert abs((claims["exp"] - time.time()) - 3600) < 30


def test_client_token_lasts_30_days(client, data):
    body, claims = _login(client, "alice@test.com")
    assert body["expires_in"] == 30 * 24 * 3600
    assert abs((claims["exp"] - time.time()) - 30 * 24 * 3600) < 30


def test_token_lifetimes_are_configurable(client, data, monkeypatch):
    monkeypatch.setattr(settings, "access_token_expire_minutes", 15)
    monkeypatch.setattr(settings, "client_token_expire_days", 7)
    assert _login(client, "admin@test.com")[0]["expires_in"] == 15 * 60
    assert _login(client, "alice@test.com")[0]["expires_in"] == 7 * 24 * 3600


def test_long_client_token_still_works_on_protected_routes(client, data):
    body, _ = _login(client, "alice@test.com")
    r = client.get("/vehicles", headers={"Authorization": f"Bearer {body['access_token']}"})
    assert r.status_code == 200


# ---------- Changer son mot de passe ----------

def test_change_password(client, data, alice_h):
    r = client.post("/auth/change-password", headers=alice_h,
                    json={"current_password": PASSWORD, "new_password": "NouveauMdp9"})
    assert r.status_code == 204
    assert client.post("/auth/login", json={"email": "alice@test.com", "password": PASSWORD}).status_code == 401
    assert client.post("/auth/login", json={"email": "alice@test.com", "password": "NouveauMdp9"}).status_code == 200


def test_change_password_errors(client, data, alice_h):
    def change(current, new):
        return client.post("/auth/change-password", headers=alice_h,
                           json={"current_password": current, "new_password": new})
    wrong = change("faux", "NouveauMdp9")
    assert wrong.status_code == 400 and "actuel incorrect" in wrong.json()["detail"]
    assert change(PASSWORD, PASSWORD).status_code == 400          # identique
    assert change(PASSWORD, "court").status_code == 422           # < 8 caractères
    assert change(PASSWORD, "é" * 40).status_code == 422          # > 72 octets
    assert client.post("/auth/change-password",
                       json={"current_password": PASSWORD, "new_password": "NouveauMdp9"}).status_code == 401
    # rien n'a changé
    assert client.post("/auth/login", json={"email": "alice@test.com", "password": PASSWORD}).status_code == 200


def test_admin_changes_own_password(client, data, admin_h):
    r = client.post("/auth/change-password", headers=admin_h,
                    json={"current_password": PASSWORD, "new_password": "AdminNouveau1"})
    assert r.status_code == 204
    assert client.post("/auth/login", json={"email": "admin@test.com", "password": "AdminNouveau1"}).status_code == 200
