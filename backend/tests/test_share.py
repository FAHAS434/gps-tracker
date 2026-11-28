"""Partage de position : lien temporaire et page publique."""

from datetime import datetime, timedelta, timezone

from sqlalchemy import select

from app.database import SessionLocal
from app.models.share import ShareLink


def _token(url):
    return url.rsplit("/", 1)[-1]


def test_create_link_and_public_access_without_login(client, data, alice_h):
    vid = data["alice_vehicles"][0]
    r = client.post(f"/vehicles/{vid}/share", headers=alice_h, json={"hours": 4})
    assert r.status_code == 201, r.text
    body = r.json()
    assert body["url"].startswith("http://testserver/share/")
    token = _token(body["url"])
    assert len(token) >= 40   # 32 octets aléatoires
    expires = datetime.fromisoformat(body["expires_at"])
    assert timedelta(hours=3, minutes=59) < expires - datetime.now(timezone.utc) <= timedelta(hours=4)

    # Public : sans token d'authentification
    pos = client.get(f"/share/{token}/position")
    assert pos.status_code == 200
    p = pos.json()
    assert p["vehicle_name"] == "Alice 1"
    assert "plate" not in p and "imei" not in p          # jamais la plaque ni l'IMEI
    assert pos.headers["referrer-policy"] == "no-referrer"

    page = client.get(f"/share/{token}")
    assert page.status_code == 200 and "text/html" in page.headers["content-type"]
    assert "Alice 1" in page.text and "leaflet" in page.text
    assert "A-1" not in page.text                         # plaque absente
    assert page.headers["x-robots-tag"].startswith("noindex")


def test_hours_must_be_between_1_and_24(client, data, alice_h):
    vid = data["alice_vehicles"][0]
    for hours in (0, 25, -1):
        assert client.post(f"/vehicles/{vid}/share", headers=alice_h, json={"hours": hours}).status_code == 422
    assert client.post(f"/vehicles/{vid}/share", headers=alice_h, json={"hours": 24}).status_code == 201


def test_url_uses_forwarded_https_behind_proxy(client, data, alice_h):
    r = client.post(f"/vehicles/{data['alice_vehicles'][0]}/share", headers={
        **alice_h, "X-Forwarded-Proto": "https", "Host": "gps-tracker-api.onrender.com"}, json={"hours": 1})
    assert r.json()["url"].startswith("https://gps-tracker-api.onrender.com/share/")


def test_public_base_url_setting(client, data, alice_h, monkeypatch):
    from app.config import settings
    monkeypatch.setattr(settings, "public_base_url", "https://api.exemple.ma/")
    r = client.post(f"/vehicles/{data['alice_vehicles'][0]}/share", headers=alice_h, json={"hours": 1})
    assert r.json()["url"].startswith("https://api.exemple.ma/share/")


def test_expired_link_is_410(client, data, alice_h):
    url = client.post(f"/vehicles/{data['alice_vehicles'][0]}/share", headers=alice_h, json={"hours": 1}).json()["url"]
    with SessionLocal() as db:
        link = db.scalar(select(ShareLink))
        link.expires_at = datetime.now(timezone.utc) - timedelta(seconds=1)
        db.commit()
    assert client.get(f"/share/{_token(url)}/position").status_code == 410
    page = client.get(f"/share/{_token(url)}")
    assert page.status_code == 410 and "expiré" in page.text and "Alice" not in page.text


def test_revoked_link_is_410_and_disappears_from_list(client, data, alice_h, bob_h):
    vid = data["alice_vehicles"][0]
    link = client.post(f"/vehicles/{vid}/share", headers=alice_h, json={"hours": 2}).json()
    assert [s["id"] for s in client.get(f"/vehicles/{vid}/shares", headers=alice_h).json()] == [link["id"]]
    assert client.delete(f"/share-links/{link['id']}", headers=bob_h).status_code == 404   # pas à Bob
    assert client.delete(f"/share-links/{link['id']}", headers=alice_h).status_code == 204
    assert client.get(f"/share/{_token(link['url'])}/position").status_code == 410
    assert client.get(f"/vehicles/{vid}/shares", headers=alice_h).json() == []


def test_unknown_token_is_404(client, data):
    assert client.get("/share/inconnu/position").status_code == 404
    assert client.get("/share/inconnu").status_code == 404


def test_cannot_share_other_client_vehicle(client, data, alice_h):
    r = client.post(f"/vehicles/{data['bob_vehicles'][0]}/share", headers=alice_h, json={"hours": 1})
    assert r.status_code == 404
    assert client.post(f"/vehicles/{data['alice_vehicles'][0]}/share", json={"hours": 1}).status_code == 401


def test_vehicle_name_is_html_escaped(client, data, alice_h, admin_h):
    vid = data["alice_vehicles"][0]
    client.patch(f"/vehicles/{vid}", headers=admin_h, json={"name": "<script>alert(1)</script>"})
    url = client.post(f"/vehicles/{vid}/share", headers=alice_h, json={"hours": 1}).json()["url"]
    page = client.get(f"/share/{_token(url)}").text
    assert "<script>alert(1)</script>" not in page
    assert "&lt;script&gt;alert(1)&lt;/script&gt;" in page


def test_link_dies_with_vehicle(client, data, alice_h, admin_h):
    vid = data["alice_vehicles"][0]
    url = client.post(f"/vehicles/{vid}/share", headers=alice_h, json={"hours": 1}).json()["url"]
    client.delete(f"/vehicles/{vid}", headers=admin_h)
    assert client.get(f"/share/{_token(url)}/position").status_code == 404
