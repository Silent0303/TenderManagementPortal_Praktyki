from typing import Any, Dict, List, Literal, Optional
from pydantic import BaseModel, Field


class ScrapeRequest(BaseModel):
    url: str
    selector: Optional[str] = None


class TenderExcelItem(BaseModel):
    externalId: str
    title: str
    score: int
    scoreBreakdown: Optional[str] = None
    status: Optional[str] = None
    publicationDate: Optional[str] = None
    runInfo: Optional[str] = None
    description: Optional[str] = None


class ExcelExportRequest(BaseModel):
    tenders: List[TenderExcelItem]


class SmtpConfig(BaseModel):
    host: Optional[str] = None
    port: Optional[int] = 587
    username: Optional[str] = None
    password: Optional[str] = None


class EmailExcelRequest(BaseModel):
    tenders: List[TenderExcelItem]
    emails: List[str]
    subject: Optional[str] = "Raport przetargow z aplikacji"
    smtp: Optional[SmtpConfig] = None


# --- AI Analysis models ---


class AiTenderInput(BaseModel):
    tender_id: int
    external_id: Optional[str] = ""
    title: str = ""
    description: Optional[str] = ""
    organization: Optional[str] = None
    source: Optional[str] = None
    deadline: Optional[str] = None
    score: Optional[int] = 0
    status: Optional[str] = "NEW"
    matched_categories: Optional[str] = None


class AiProviderConfig(BaseModel):
    provider: str
    base_url: Optional[str] = None
    api_key: Optional[str] = ""
    model: str


class AiAnalyzeRequest(BaseModel):
    tenders: List[AiTenderInput] = Field(default_factory=list)
    ai_config: AiProviderConfig
    mode: Literal["TENDER_ANALYSIS", "ENDPOINT_AUDIT"] = "TENDER_ANALYSIS"
    user_prompt: str
    max_recommendations: Optional[int] = 10


class AiRecommendation(BaseModel):
    tender_id: int
    confidence: Literal["HIGH", "MEDIUM", "LOW"] = "MEDIUM"
    reason: str = ""


class AiEndpointFinding(BaseModel):
    source: str
    severity: Literal["INFO", "WARN", "ERROR"] = "INFO"
    finding: str


class AiEndpointStat(BaseModel):
    source: str
    tenders_count: int
    missing_deadline_pct: float
    missing_organization_pct: float
    missing_description_pct: float
    avg_description_length: int
    duplicate_titles_count: int
    avg_score: float
    quality_score: int


class AiUsageInfo(BaseModel):
    input_tokens: Optional[int] = None
    output_tokens: Optional[int] = None
    thinking_tokens: Optional[int] = None
    cached_tokens: Optional[int] = None
    total_tokens: Optional[int] = None


class AiAnalyzeResponse(BaseModel):
    summary_markdown: str
    recommended_to_observe: List[AiRecommendation] = Field(default_factory=list)
    endpoint_findings: List[AiEndpointFinding] = Field(default_factory=list)
    endpoint_stats: List[AiEndpointStat] = Field(default_factory=list)
    usage: Optional[AiUsageInfo] = None
    raw_fallback: bool = False
    meta: Dict[str, Any] = Field(default_factory=dict)
