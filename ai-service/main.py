import psycopg

from ai_client import analyse_incident_with_rag
from schemas import RAGIncidentAnalysis
from fastapi import FastAPI, HTTPException
from pydantic import BaseModel, Field
from openai import OpenAIError

from ai_client import analyse_incident_structured
from schemas import IncidentAnalysis

app = FastAPI(
    title="ResolveAI AI Service",
    version="0.1.0"
)


class IncidentRequest(BaseModel):
    description: str = Field(
        min_length=5,
        max_length=2000
    )

class RAGIncidentResponse(BaseModel):
    description: str
    analysis: RAGIncidentAnalysis

class IncidentResponse(BaseModel):
    description: str
    analysis: IncidentAnalysis


@app.get("/health")
def health_check():
    return {
        "service": "resolveai-ai-service",
        "status": "UP"
    }


@app.post(
    "/incidents/analyse",
    response_model=IncidentResponse
)
def analyse(request: IncidentRequest):
    try:
        result = analyse_incident_structured(
            request.description
        )

        return IncidentResponse(
            description=request.description,
            analysis=result
        )

    except (OpenAIError, ValueError):
        raise HTTPException(
            status_code=502,
            detail="AI service is currently unavailable"
        )
@app.post(
    "/incidents/analyse/rag",
    response_model=RAGIncidentResponse
)
def analyse_rag(request: IncidentRequest):

    try:
        result = analyse_incident_with_rag(
            request.description
        )

        return RAGIncidentResponse(
            description=request.description,
            analysis=result
        )

    except (OpenAIError, ValueError, psycopg.Error):

        raise HTTPException(
            status_code=502,
            detail="RAG service is currently unavailable"
        )