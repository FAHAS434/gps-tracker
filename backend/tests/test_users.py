from tests.conftest import PASSWORD

NEW = {"name": "Nouveau Client", "email": "nouveau@test.com", "password": "Motdepasse1"}


def test_users_require_token(client, data):
    assert client.get("/users").status_code == 401
    assert client.post("/users", json=NEW).status_code == 401


def test_client_cannot_list_or_create_users(client, data, alice_h):
    assert client.get("/users", headers=alice_h).status_code == 403
    assert client.post("/users", headers=alice_h, json=NEW).status_code == 403


def test_admin_lists_users_without_password_hash(client, data, admin_h):
    r = client.get("/users", headers=admin_h)
    assert r.status_code == 200
    emails = [u["email"] for u in r.json()]
    assert emails == ["admin@test.com", "alice@test.com", "bob@test.com"]
    assert all("password_hash" not in u and "password" not in u for u in r.json())


def test_admin_filters_clients(client, data, admin_h):
    r = client.get("/users?role=client", headers=admin_h)
    assert [u["email"] for u in r.json()] == ["alice@test.com", "bob@test.com"]
    assert client.get("/users?role=pirate", headers=admin_h).status_code == 422


def test_admin_creates_client_who_can_log_in(client, data, admin_h):
    r = client.post("/users", headers=admin_h, json={**NEW, "email": "  Nouveau@Test.com "})
    assert r.status_code == 201, r.text
    body = r.json()
    assert body["role"] == "client"  # rôle par défaut
    assert body["email"] == "nouveau@test.com"  # stocké en minuscules
    assert "password" not in body and "password_hash" not in body

    login = client.post("/auth/login", json={"email": "nouveau@test.com", "password": NEW["password"]})
    assert login.status_code == 200
    # Le nouveau client ne voit aucun véhicule (il n'en a pas encore)
    headers = {"Authorization": f"Bearer {login.json()['access_token']}"}
    assert client.get("/vehicles", headers=headers).json() == []


def test_admin_can_then_assign_vehicle_to_new_client(client, data, admin_h):
    new_id = client.post("/users", headers=admin_h, json=NEW).json()["id"]
    r = client.post("/vehicles", headers=admin_h,
                    json={"name": "Van", "plate": "N-9", "imei": "999999999999991", "user_id": new_id})
    assert r.status_code == 201


def test_duplicate_email_is_409(client, data, admin_h):
    r = client.post("/users", headers=admin_h, json={**NEW, "email": "ALICE@test.com"})
    assert r.status_code == 409


def test_invalid_payloads_are_422(client, data, admin_h):
    bad = [
        {**NEW, "email": "pas-un-email"},
        {**NEW, "password": "court"},          # moins de 8 caractères
        {**NEW, "password": "é" * 40},         # 80 octets > limite bcrypt
        {**NEW, "name": "   "},
        {**NEW, "role": "superadmin"},
    ]
    for payload in bad:
        assert client.post("/users", headers=admin_h, json=payload).status_code == 422, payload


def test_existing_login_still_works(client, data):
    r = client.post("/auth/login", json={"email": "alice@test.com", "password": PASSWORD})
    assert r.status_code == 200


# ---------- Modifier / supprimer ----------

def test_admin_updates_client(client, data, admin_h):
    r = client.patch(f"/users/{data['alice']}", headers=admin_h,
                     json={"name": "Alice Martin", "email": "ALICE.M@test.com"})
    assert r.status_code == 200
    assert r.json()["name"] == "Alice Martin"
    assert r.json()["email"] == "alice.m@test.com"
    # l'ancien mot de passe marche toujours avec le nouvel email
    assert client.post("/auth/login", json={"email": "alice.m@test.com", "password": PASSWORD}).status_code == 200


def test_admin_changes_client_password(client, data, admin_h):
    r = client.patch(f"/users/{data['alice']}", headers=admin_h, json={"password": "NouveauMdp9"})
    assert r.status_code == 200
    assert client.post("/auth/login", json={"email": "alice@test.com", "password": PASSWORD}).status_code == 401
    assert client.post("/auth/login", json={"email": "alice@test.com", "password": "NouveauMdp9"}).status_code == 200


def test_update_invalid_or_duplicate(client, data, admin_h):
    uid = data["alice"]
    assert client.patch(f"/users/{uid}", headers=admin_h, json={"email": "bob@test.com"}).status_code == 409
    assert client.patch(f"/users/{uid}", headers=admin_h, json={"password": "court"}).status_code == 422
    assert client.patch(f"/users/{uid}", headers=admin_h, json={"name": None}).status_code == 422
    assert client.patch(f"/users/{uid}", headers=admin_h, json={"email": "pas-un-email"}).status_code == 422
    assert client.patch("/users/99999", headers=admin_h, json={"name": "X"}).status_code == 404


def test_role_cannot_be_changed_by_patch(client, data, admin_h):
    r = client.patch(f"/users/{data['alice']}", headers=admin_h, json={"role": "admin"})
    assert r.status_code == 200
    assert r.json()["role"] == "client"  # champ ignoré


def test_admin_deletes_client_and_its_vehicles(client, data, admin_h):
    r = client.delete(f"/users/{data['alice']}", headers=admin_h)
    assert r.status_code == 204
    emails = [u["email"] for u in client.get("/users", headers=admin_h).json()]
    assert "alice@test.com" not in emails
    remaining = [v["id"] for v in client.get("/vehicles", headers=admin_h).json()]
    assert sorted(remaining) == sorted(data["bob_vehicles"])  # véhicules d'Alice supprimés, Bob intact
    assert client.post("/auth/login", json={"email": "alice@test.com", "password": PASSWORD}).status_code == 401


def test_deleted_client_token_stops_working(client, data, admin_h, alice_h):
    client.delete(f"/users/{data['alice']}", headers=admin_h)
    assert client.get("/vehicles", headers=alice_h).status_code == 401


def test_admin_cannot_delete_himself(client, data, admin_h):
    r = client.delete(f"/users/{data['admin']}", headers=admin_h)
    assert r.status_code == 400
    assert client.delete("/users/99999", headers=admin_h).status_code == 404


def test_client_cannot_update_or_delete_users(client, data, alice_h):
    assert client.patch(f"/users/{data['bob']}", headers=alice_h, json={"name": "X"}).status_code == 403
    assert client.delete(f"/users/{data['bob']}", headers=alice_h).status_code == 403
