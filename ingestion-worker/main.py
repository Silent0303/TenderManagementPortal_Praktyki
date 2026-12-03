import hmac
import os
from typing import Optional

from fastapi import Depends, FastAPI, Header, HTTPException

from ai_analyzer import run_ai_analysis
from email_sender import send_excel_email
from excel_export import generate_excel_export
from models import (
    AiAnalyzeRequest,
    AiAnalyzeResponse,
    EmailExcelRequest,
    ExcelExportRequest,
    ScrapeRequest,
)
from scraper import scrape_url

INTERNAL_API_KEY = os.getenv("INTERNAL_API_KEY", "super_tajny_klucz_python_ingestion_2026")


def verify_api_key(
    x_api_key: Optional[str] = Header(default=None, alias="X-API-KEY"),
) -> None:
    if INTERNAL_API_KEY and not hmac.compare_digest(x_api_key or "", INTERNAL_API_KEY):
        raise HTTPException(
            status_code=401,
            detail="Nieprawidłowy lub brakujący klucz X-API-KEY.",
        )


app = FastAPI(
    title="Scraper, Excel & AI Analysis Worker",
    dependencies=[Depends(verify_api_key)],
)


@app.post("/scrape")
def scrape_page(req: ScrapeRequest):
    return scrape_url(req.url, req.selector)


@app.post("/excel/export")
def export_excel(req: ExcelExportRequest):
    return generate_excel_export(req.tenders)


@app.post("/excel/email")
def email_excel(req: EmailExcelRequest):
    return send_excel_email(req.tenders, req.emails, req.subject, req.smtp)


@app.post("/api/internal/ai/analyze", response_model=AiAnalyzeResponse)
def analyze_tenders_with_ai(req: AiAnalyzeRequest):
    return run_ai_analysis(req)
