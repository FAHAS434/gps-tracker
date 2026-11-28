"""Consommation estimée : litres = km × L/100 km ÷ 100 ; coût = litres × prix du litre (DH)."""

from app.models.vehicle import Vehicle


def liters(vehicle: Vehicle, km: float) -> float | None:
    if not vehicle.fuel_consumption_l100:
        return None
    return round(km * vehicle.fuel_consumption_l100 / 100, 1)


def cost_dh(vehicle: Vehicle, km: float) -> float | None:
    """Coût en DH (calculé sur les litres non arrondis), None si consommation ou prix non réglés."""
    if not vehicle.fuel_consumption_l100 or not vehicle.fuel_price_dh:
        return None
    return round(km * vehicle.fuel_consumption_l100 / 100 * vehicle.fuel_price_dh, 2)
