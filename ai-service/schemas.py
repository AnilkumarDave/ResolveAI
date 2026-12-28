from typing import Literal
from pydantic import BaseModel


class IncidentAnalysis(BaseModel):
    category: Literal[
        "Network",
        "Hardware",
        "Software",
        "Access",
        "Cybersecurity",
        "Other"
    ]

    severity: Literal[
        "Low",
        "Medium",
        "High",
        "Critical"
    ]

    summary: str
    troubleshooting_steps: list[str]
    escalation_required: bool

class RAGIncidentAnalysis(IncidentAnalysis):
    source_document_ids: list[str]