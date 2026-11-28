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
