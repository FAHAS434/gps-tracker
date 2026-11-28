"""Création automatique du premier admin (ADMIN_EMAIL / ADMIN_PASSWORD)."""

from sqlalchemy import select

from app.bootstrap import ensure_admin
from app.config import settings
from app.database import SessionLocal
from app.models.user import User, UserRole
from app.security import verify_password


def _admins(db):
    return list(db.scalars(select(User).where(User.role == UserRole.admin)))


def test_creates_admin_once(monkeypatch):
    monkeypatch.setattr(settings, "admin_email", "  Boss@Example.com ")
    monkeypatch.setattr(settings, "admin_password", "SuperSecret1")
    with SessionLocal() as db:
        ensure_admin(db)
        ensure_admin(db)  # 2e démarrage : pas de doublon
        admins = _admins(db)
        assert [a.email for a in admins] == ["boss@example.com"]
        assert verify_password("SuperSecret1", admins[0].password_hash)


def test_existing_password_is_never_overwritten(monkeypatch):
    monkeypatch.setattr(settings, "admin_email", "boss@example.com")
    monkeypatch.setattr(settings, "admin_password", "SuperSecret1")
    with SessionLocal() as db:
        ensure_admin(db)
    monkeypatch.setattr(settings, "admin_password", "AutreMotDePasse2")
    with SessionLocal() as db:
        ensure_admin(db)
        assert verify_password("SuperSecret1", _admins(db)[0].password_hash)


def test_nothing_without_variables(monkeypatch):
    monkeypatch.setattr(settings, "admin_email", "")
    monkeypatch.setattr(settings, "admin_password", "")
    with SessionLocal() as db:
        ensure_admin(db)
        assert _admins(db) == []


def test_short_password_is_refused(monkeypatch):
    monkeypatch.setattr(settings, "admin_email", "boss@example.com")
    monkeypatch.setattr(settings, "admin_password", "court")
    with SessionLocal() as db:
        ensure_admin(db)
        assert _admins(db) == []


def test_created_admin_can_log_in(client, monkeypatch):
    monkeypatch.setattr(settings, "admin_email", "boss@example.com")
    monkeypatch.setattr(settings, "admin_password", "SuperSecret1")
    with SessionLocal() as db:
        ensure_admin(db)
    r = client.post("/auth/login", json={"email": "boss@example.com", "password": "SuperSecret1"})
    assert r.status_code == 200
