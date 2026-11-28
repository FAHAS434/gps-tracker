"""Export PDF du rapport journalier d'un mois (fpdf2, police Helvetica)."""

from datetime import datetime

from fpdf import FPDF, XPos, YPos

from app.schemas.report import DailyReportOut

MONTHS_FR = ["janvier", "février", "mars", "avril", "mai", "juin", "juillet", "août",
             "septembre", "octobre", "novembre", "décembre"]
DAYS_FR = ["lun.", "mar.", "mer.", "jeu.", "ven.", "sam.", "dim."]


def _latin1(text: str) -> str:
    """Les polices PDF de base ne gèrent que le latin-1 (français OK, pas l'arabe)."""
    return text.encode("latin-1", "replace").decode("latin-1")


def _duration(minutes: int) -> str:
    return f"{minutes // 60} h {minutes % 60:02d}"


def _km(value: float) -> str:
    return f"{value:.1f}".replace(".", ",")


def daily_report_pdf(report: DailyReportOut, generated_at: datetime) -> bytes:
    year, month = (int(x) for x in report.month.split("-"))
    pdf = FPDF(format="A4")
    pdf.set_title(_latin1(f"Kilométrage {report.vehicle_name} {report.month}"))
    pdf.set_author("GPS Tracker")
    pdf.add_page()

    # En-tête
    pdf.set_font("Helvetica", "B", 18)
    pdf.set_text_color(21, 101, 192)
    pdf.cell(0, 10, _latin1("Rapport de kilométrage"), new_x=XPos.LMARGIN, new_y=YPos.NEXT)
    pdf.set_text_color(31, 41, 55)
    pdf.set_font("Helvetica", "", 12)
    pdf.cell(0, 7, _latin1(f"{report.vehicle_name} - {report.plate}"), new_x=XPos.LMARGIN, new_y=YPos.NEXT)
    pdf.cell(0, 7, _latin1(f"{MONTHS_FR[month - 1].capitalize()} {year}"), new_x=XPos.LMARGIN, new_y=YPos.NEXT)
    if report.simulated:
        pdf.set_text_color(183, 28, 28)
        pdf.cell(0, 7, _latin1("Données simulées (mode démonstration)"), new_x=XPos.LMARGIN, new_y=YPos.NEXT)
        pdf.set_text_color(31, 41, 55)
    pdf.ln(4)

    # Tableau
    widths = (55, 45, 45, 45)
    headers = ("Date", "Distance (km)", "Conduite", "Vitesse max")
    pdf.set_font("Helvetica", "B", 11)
    pdf.set_fill_color(232, 240, 250)
    for w, h in zip(widths, headers):
        pdf.cell(w, 8, _latin1(h), border=1, fill=True, align="C")
    pdf.ln()
    pdf.set_font("Helvetica", "", 11)
    for row in report.days:
        label = f"{DAYS_FR[row.date.weekday()]} {row.date.strftime('%d/%m/%Y')}"
        pdf.cell(widths[0], 7, _latin1(label), border=1)
        pdf.cell(widths[1], 7, _km(row.distance_km), border=1, align="R")
        pdf.cell(widths[2], 7, _duration(row.driving_minutes), border=1, align="R")
        pdf.cell(widths[3], 7, f"{round(row.max_speed_kmh)} km/h", border=1, align="R")
        pdf.ln()
    pdf.set_font("Helvetica", "B", 11)
    pdf.cell(widths[0], 8, "Total", border=1, fill=True)
    pdf.cell(widths[1], 8, _km(report.total_km), border=1, fill=True, align="R")
    pdf.cell(widths[2], 8, _duration(report.total_driving_minutes), border=1, fill=True, align="R")
    pdf.cell(widths[3], 8, "", border=1, fill=True)
    pdf.ln(12)

    pdf.set_font("Helvetica", "I", 9)
    pdf.set_text_color(95, 107, 122)
    pdf.cell(0, 6, _latin1(f"Généré le {generated_at.strftime('%d/%m/%Y à %H:%M')} - GPS Tracker"))
    return bytes(pdf.output())
