from app.config import settings

URL = "https://github.com/FAHAS434/gps-tracker/releases/latest/download/gps-tracker.apk"


def test_no_update_by_default(client):
    r = client.get("/app/version")
    assert r.status_code == 200
    assert r.json() == {"version_code": 0, "version_name": "", "download_url": "", "release_notes": ""}


def test_configured_version_is_public(client, monkeypatch):
    monkeypatch.setattr(settings, "app_version_code", 7)
    monkeypatch.setattr(settings, "app_version_name", "1.2.0")
    monkeypatch.setattr(settings, "app_download_url", URL)
    monkeypatch.setattr(settings, "app_release_notes", "Rapports de kilométrage")
    r = client.get("/app/version")   # sans token
    assert r.json() == {"version_code": 7, "version_name": "1.2.0", "download_url": URL,
                        "release_notes": "Rapports de kilométrage"}


def test_non_https_link_is_never_proposed(client, monkeypatch):
    monkeypatch.setattr(settings, "app_version_code", 7)
    monkeypatch.setattr(settings, "app_download_url", "http://exemple.ma/app.apk")
    assert client.get("/app/version").json()["version_code"] == 0
    monkeypatch.setattr(settings, "app_download_url", "")
    assert client.get("/app/version").json()["version_code"] == 0
