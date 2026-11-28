NEW = {"name": "Nouveau", "plate": "N-1", "imei": "333333333333331"}


# ---------- Sans authentification ----------

def test_list_without_token_is_401(client, data):
    assert client.get("/vehicles").status_code == 401


# ---------- Isolation entre clients ----------

def test_client_lists_only_own_vehicles(client, data, alice_h, bob_h):
    alice = client.get("/vehicles", headers=alice_h).json()
    bob = client.get("/vehicles", headers=bob_h).json()

    assert sorted(v["id"] for v in alice) == sorted(data["alice_vehicles"])
    assert all(v["user_id"] == data["alice"] for v in alice)
    assert [v["id"] for v in bob] == data["bob_vehicles"]
    assert all(v["user_id"] == data["bob"] for v in bob)


def test_client_cannot_use_user_id_filter_to_see_others(client, data, alice_h):
    r = client.get(f"/vehicles?user_id={data['bob']}", headers=alice_h)
    assert r.status_code == 200
    ids = [v["id"] for v in r.json()]
    assert sorted(ids) == sorted(data["alice_vehicles"])
    assert not set(ids) & set(data["bob_vehicles"])


def test_client_cannot_read_other_client_vehicle(client, data, alice_h):
    bob_vehicle = data["bob_vehicles"][0]
    r = client.get(f"/vehicles/{bob_vehicle}", headers=alice_h)
    # 404 et pas 403 : Alice ne doit même pas savoir que le véhicule existe
    assert r.status_code == 404


def test_client_can_read_own_vehicle(client, data, alice_h):
    vid = data["alice_vehicles"][0]
    r = client.get(f"/vehicles/{vid}", headers=alice_h)
    assert r.status_code == 200
    assert r.json()["user_id"] == data["alice"]


def test_new_vehicle_for_bob_is_invisible_to_alice(client, data, admin_h, alice_h, bob_h):
    r = client.post("/vehicles", headers=admin_h, json={**NEW, "user_id": data["bob"]})
    assert r.status_code == 201
    new_id = r.json()["id"]

    assert new_id not in [v["id"] for v in client.get("/vehicles", headers=alice_h).json()]
    assert client.get(f"/vehicles/{new_id}", headers=alice_h).status_code == 404
    assert new_id in [v["id"] for v in client.get("/vehicles", headers=bob_h).json()]


# ---------- Un client ne peut rien modifier ----------

def test_client_cannot_create(client, data, alice_h):
    r = client.post("/vehicles", headers=alice_h, json={**NEW, "user_id": data["alice"]})
    assert r.status_code == 403


def test_client_cannot_update_even_own_vehicle(client, data, alice_h):
    vid = data["alice_vehicles"][0]
    r = client.patch(f"/vehicles/{vid}", headers=alice_h, json={"name": "Piraté"})
    assert r.status_code == 403


def test_client_cannot_delete(client, data, alice_h, bob_h):
    for vid in (data["alice_vehicles"][0], data["bob_vehicles"][0]):
        assert client.delete(f"/vehicles/{vid}", headers=alice_h).status_code == 403
    # le véhicule de Bob existe toujours
    assert client.get(f"/vehicles/{data['bob_vehicles'][0]}", headers=bob_h).status_code == 200


# ---------- Admin ----------

def test_admin_lists_all_and_can_filter(client, data, admin_h):
    all_ids = [v["id"] for v in client.get("/vehicles", headers=admin_h).json()]
    assert sorted(all_ids) == sorted(data["alice_vehicles"] + data["bob_vehicles"])

    bob_only = client.get(f"/vehicles?user_id={data['bob']}", headers=admin_h).json()
    assert [v["id"] for v in bob_only] == data["bob_vehicles"]


def test_admin_crud(client, data, admin_h):
    r = client.post("/vehicles", headers=admin_h, json={**NEW, "plate": "  N-1  ", "user_id": data["alice"]})
    assert r.status_code == 201
    v = r.json()
    assert v["plate"] == "N-1"  # espaces retirés

    r = client.patch(f"/vehicles/{v['id']}", headers=admin_h, json={"name": "Renommé", "user_id": data["bob"]})
    assert r.status_code == 200
    assert r.json()["name"] == "Renommé"
    assert r.json()["user_id"] == data["bob"]
    assert r.json()["plate"] == "N-1"  # champ non envoyé = inchangé

    assert client.delete(f"/vehicles/{v['id']}", headers=admin_h).status_code == 204
    assert client.get(f"/vehicles/{v['id']}", headers=admin_h).status_code == 404


def test_admin_duplicate_plate_or_imei_is_409(client, data, admin_h):
    r = client.post("/vehicles", headers=admin_h, json={**NEW, "plate": "A-1", "user_id": data["alice"]})
    assert r.status_code == 409
    r = client.post("/vehicles", headers=admin_h, json={**NEW, "imei": "111111111111111", "user_id": data["alice"]})
    assert r.status_code == 409
    vid = data["bob_vehicles"][0]
    r = client.patch(f"/vehicles/{vid}", headers=admin_h, json={"plate": "A-1"})
    assert r.status_code == 409


def test_admin_unknown_owner_is_422(client, data, admin_h):
    r = client.post("/vehicles", headers=admin_h, json={**NEW, "user_id": 99999})
    assert r.status_code == 422


def test_admin_invalid_imei_is_422(client, data, admin_h):
    r = client.post("/vehicles", headers=admin_h, json={**NEW, "imei": "abc-123", "user_id": data["alice"]})
    assert r.status_code == 422


def test_admin_cannot_set_required_field_to_null(client, data, admin_h):
    vid = data["alice_vehicles"][0]
    r = client.patch(f"/vehicles/{vid}", headers=admin_h, json={"name": None})
    assert r.status_code == 422


def test_admin_unknown_vehicle_is_404(client, data, admin_h):
    assert client.get("/vehicles/99999", headers=admin_h).status_code == 404
    assert client.patch("/vehicles/99999", headers=admin_h, json={"name": "x"}).status_code == 404
    assert client.delete("/vehicles/99999", headers=admin_h).status_code == 404
