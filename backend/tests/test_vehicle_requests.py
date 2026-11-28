"""Demandes d'ajout de véhicule (client -> atelier)."""

REQ = {"brand": "Dacia", "model": "Logan", "plate": " 12345-a-1 "}


def test_client_creates_request_and_sees_only_his(client, data, alice_h, bob_h):
    r = client.post("/vehicle-requests", headers=alice_h, json=REQ)
    assert r.status_code == 201, r.text
    body = r.json()
    assert (body["brand"], body["model"], body["plate"]) == ("Dacia", "Logan", "12345-A-1")
    assert body["status"] == "pending" and body["handled_at"] is None
    assert (body["user_name"], body["user_email"]) == ("Alice", "alice@test.com")
    client.post("/vehicle-requests", headers=bob_h, json={**REQ, "plate": "B-9"})
    assert [x["plate"] for x in client.get("/vehicle-requests", headers=alice_h).json()] == ["12345-A-1"]
    assert [x["plate"] for x in client.get("/vehicle-requests", headers=bob_h).json()] == ["B-9"]


def test_admin_sees_all_and_marks_done(client, data, alice_h, bob_h, admin_h):
    a = client.post("/vehicle-requests", headers=alice_h, json=REQ).json()
    client.post("/vehicle-requests", headers=bob_h, json={**REQ, "plate": "B-9"})
    assert len(client.get("/vehicle-requests", headers=admin_h).json()) == 2

    r = client.post(f"/vehicle-requests/{a['id']}/done", headers=admin_h)
    assert r.status_code == 200
    assert r.json()["status"] == "done" and r.json()["handled_at"] is not None
    assert client.post(f"/vehicle-requests/{a['id']}/done", headers=admin_h).status_code == 200  # idempotent

    pending = client.get("/vehicle-requests?status=pending", headers=admin_h).json()
    assert [x["plate"] for x in pending] == ["B-9"]
    done = client.get("/vehicle-requests?status=done", headers=admin_h).json()
    assert [x["plate"] for x in done] == ["12345-A-1"]
    # le client voit que sa demande est traitée
    assert client.get("/vehicle-requests", headers=alice_h).json()[0]["status"] == "done"


def test_client_cannot_mark_done_or_create_vehicle(client, data, alice_h):
    rid = client.post("/vehicle-requests", headers=alice_h, json=REQ).json()["id"]
    assert client.post(f"/vehicle-requests/{rid}/done", headers=alice_h).status_code == 403
    # Le client ne peut PAS créer de véhicule directement
    r = client.post("/vehicles", headers=alice_h,
                    json={"name": "Dacia Logan", "plate": "12345-A-1", "imei": "999", "user_id": data["alice"]})
    assert r.status_code == 403


def test_validation_and_limits(client, data, alice_h, admin_h):
    for bad in ({**REQ, "brand": "  "}, {**REQ, "model": ""}, {**REQ, "plate": "x" * 21}, {"brand": "Dacia"}):
        assert client.post("/vehicle-requests", headers=alice_h, json=bad).status_code == 422
    for i in range(5):
        assert client.post("/vehicle-requests", headers=alice_h, json={**REQ, "plate": f"P-{i}"}).status_code == 201
    r = client.post("/vehicle-requests", headers=alice_h, json=REQ)
    assert r.status_code == 409 and "en attente" in r.json()["detail"]
    # une demande traitée libère une place
    rid = client.get("/vehicle-requests", headers=alice_h).json()[0]["id"]
    client.post(f"/vehicle-requests/{rid}/done", headers=admin_h)
    assert client.post("/vehicle-requests", headers=alice_h, json=REQ).status_code == 201


def test_errors(client, data, admin_h):
    assert client.post("/vehicle-requests", json=REQ).status_code == 401
    assert client.post("/vehicle-requests/99999/done", headers=admin_h).status_code == 404
    assert client.get("/vehicle-requests?status=autre", headers=admin_h).status_code == 422


def test_requests_deleted_with_client(client, data, alice_h, admin_h):
    client.post("/vehicle-requests", headers=alice_h, json=REQ)
    assert client.delete(f"/users/{data['alice']}", headers=admin_h).status_code == 204
    assert client.get("/vehicle-requests", headers=admin_h).json() == []
