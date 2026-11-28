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
