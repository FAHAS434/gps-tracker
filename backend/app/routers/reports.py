import re
from datetime import date

from fastapi import APIRouter, Depends, HTTPException, Query, Response
from sqlalchemy.orm import Session

from app.config import settings
from app.database import get_db
from app.dependencies import get_current_user
from app.models.user import User
from app.routers.vehicles import _get_vehicle_for_user
from app.schemas.report import DailyReportOut, DayRow, MonthlyReportOut, MonthRow
from app.services import fuel, positions
from app.services.report_pdf import daily_report_pdf
from app.services.reports import days_stats, month_bounds

router = APIRouter(prefix="/vehicles", tags=["reports"])


def _parse_month(value: str) -> tuple[int, int]:
    match = re.fullmatch(r"(\d{4})-(\d{2})", value or "")
    if not match or not 1 <= int(match.group(2)) <= 12:
        raise HTTPException(status_code=422, detail="Mois invalide (format YYYY-MM)")
    year, month = int(match.group(1)), int(match.group(2))
    if date(year, month, 1) > positions.local_now().date():
        raise HTTPException(status_code=422, detail="Le mois ne peut pas être dans le futur")
    return year, month


def _daily(vehicle, month: str) -> DailyReportOut:
    year, m = _parse_month(month)
    rows = days_stats(vehicle, *month_bounds(year, m))
    total_km = sum(r.distance_km for r in rows)
    return DailyReportOut(
        vehicle_id=vehicle.id, vehicle_name=vehicle.name, plate=vehicle.plate, month=f"{year:04d}-{m:02d}",
        simulated=settings.simulation,
        total_km=round(sum(r.distance_km for r in rows), 1),
        total_driving_minutes=sum(r.driving_minutes for r in rows),
        total_fuel_liters=fuel.liters(vehicle, total_km),
        total_fuel_cost_dh=fuel.cost_dh(vehicle, total_km),
        days=[DayRow(date=r.day, distance_km=r.distance_km, driving_minutes=r.driving_minutes,
                     max_speed_kmh=r.max_speed_kmh, fuel_liters=fuel.liters(vehicle, r.distance_km),
                     fuel_cost_dh=fuel.cost_dh(vehicle, r.distance_km)) for r in rows],
    )


@router.get("/{vehicle_id}/reports/daily", response_model=DailyReportOut)
def daily_report(
    vehicle_id: int,
    month: str = Query(description="Mois au format YYYY-MM"),
    current_user: User = Depends(get_current_user),
    db: Session = Depends(get_db),
) -> DailyReportOut:
    """Kilométrage jour par jour d'un mois (jusqu'à aujourd'hui pour le mois en cours)."""
    return _daily(_get_vehicle_for_user(vehicle_id, current_user, db), month)


@router.get("/{vehicle_id}/reports/daily.pdf", response_class=Response)
def daily_report_pdf_route(
    vehicle_id: int,
    month: str = Query(description="Mois au format YYYY-MM"),
    current_user: User = Depends(get_current_user),
    db: Session = Depends(get_db),
) -> Response:
    """Même rapport en PDF (téléchargement)."""
    vehicle = _get_vehicle_for_user(vehicle_id, current_user, db)
    report = _daily(vehicle, month)
    content = daily_report_pdf(report, positions.local_now())
    safe_plate = re.sub(r"[^A-Za-z0-9-]", "_", vehicle.plate)
    return Response(
        content=content,
        media_type="application/pdf",
        headers={"Content-Disposition": f'attachment; filename="kilometrage-{safe_plate}-{report.month}.pdf"'},
    )


@router.get("/{vehicle_id}/reports/monthly", response_model=MonthlyReportOut)
def monthly_report(
    vehicle_id: int,
    year: int = Query(ge=2000, le=2100),
    current_user: User = Depends(get_current_user),
    db: Session = Depends(get_db),
) -> MonthlyReportOut:
    """Kilométrage mois par mois d'une année (jusqu'au mois en cours)."""
    vehicle = _get_vehicle_for_user(vehicle_id, current_user, db)
    today = positions.local_now().date()
    if year > today.year:
        raise HTTPException(status_code=422, detail="L'année ne peut pas être dans le futur")
    last_month = 12 if year < today.year else today.month
    rows = days_stats(vehicle, date(year, 1, 1), month_bounds(year, last_month)[1])
    months = []
    for m in range(1, last_month + 1):
        in_month = [r for r in rows if r.day.month == m]
        km = sum(r.distance_km for r in in_month)
        months.append(MonthRow(
            month=f"{year:04d}-{m:02d}",
            distance_km=round(km, 1),
            fuel_liters=fuel.liters(vehicle, km),
            fuel_cost_dh=fuel.cost_dh(vehicle, km),
            driving_minutes=sum(r.driving_minutes for r in in_month),
            max_speed_kmh=max((r.max_speed_kmh for r in in_month), default=0.0),
        ))
    return MonthlyReportOut(
        vehicle_id=vehicle.id, vehicle_name=vehicle.name, plate=vehicle.plate, year=year,
        simulated=settings.simulation,
        total_km=round(sum(m.distance_km for m in months), 1),
        total_driving_minutes=sum(m.driving_minutes for m in months),
        total_fuel_liters=fuel.liters(vehicle, sum(m.distance_km for m in months)),
        total_fuel_cost_dh=fuel.cost_dh(vehicle, sum(m.distance_km for m in months)),
        months=months,
    )
