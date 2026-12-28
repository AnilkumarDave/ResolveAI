from unittest.mock import patch

import psycopg
import pytest

from fastapi.testclient import TestClient
from openai import OpenAIError

from main import app
from ai_client import analyse_incident_with_rag
from schemas import RAGIncidentAnalysis

client = TestClient(app)

INCIDENT = "Employee cannot connect to the company VPN"


@pytest.fixture
def rag_analysis():

    return RAGIncidentAnalysis(
        category="Network",
        severity="Medium",
        summary="VPN connectivity failure",
        troubleshooting_steps=[
            "Check internet connectivity",
            "Verify approved VPN configuration",
            "Restart VPN client"
        ],
        escalation_required=False,
        source_document_ids=["KB-001"]
    )


def test_valid_rag_incident(rag_analysis):

    with patch(
        "main.analyse_incident_with_rag",
        return_value=rag_analysis
    ) as mock_rag:

        response = client.post(
            "/incidents/analyse/rag",
            json={"description": INCIDENT}
        )

        assert response.status_code == 200

        analysis = response.json()["analysis"]

        assert analysis["category"] == "Network"
        assert analysis["severity"] == "Medium"
        assert analysis["escalation_required"] is False
        assert analysis["source_document_ids"] == ["KB-001"]
        assert len(analysis["troubleshooting_steps"]) == 3

        mock_rag.assert_called_once_with(INCIDENT)


def test_empty_rag_description():

    with patch(
        "main.analyse_incident_with_rag"
    ) as mock_rag:

        response = client.post(
            "/incidents/analyse/rag",
            json={"description": ""}
        )

        assert response.status_code == 422
        mock_rag.assert_not_called()


def test_missing_rag_description():

    with patch(
        "main.analyse_incident_with_rag"
    ) as mock_rag:

        response = client.post(
            "/incidents/analyse/rag",
            json={}
        )

        assert response.status_code == 422
        mock_rag.assert_not_called()


def test_rag_database_failure():

    with patch(
        "main.analyse_incident_with_rag",
        side_effect=psycopg.OperationalError(
            "Simulated database connection failure"
        )
    ):

        response = client.post(
            "/incidents/analyse/rag",
            json={"description": INCIDENT}
        )

        assert response.status_code == 502
        assert response.json()["detail"] == (
            "RAG service is currently unavailable"
        )


def test_rag_openai_failure():

    with patch(
        "main.analyse_incident_with_rag",
        side_effect=OpenAIError(
            "Simulated OpenAI failure"
        )
    ):

        response = client.post(
            "/incidents/analyse/rag",
            json={"description": INCIDENT}
        )

        assert response.status_code == 502


@pytest.fixture
def mocked_rag_dependencies(monkeypatch):

    monkeypatch.setenv(
        "OPENAI_MODEL",
        "gpt-6-luna"
    )

    documents = [
        {
            "document_id": "KB-001",
            "title": "VPN Troubleshooting",
            "content": "Check approved VPN configuration.",
            "similarity": 0.90
        }
    ]

    with patch(
        "ai_client.retrieve_documents",
        return_value=documents
    ) as mock_retriever:

        with patch("ai_client.OpenAI") as mock_openai:

            mock_response = (
                mock_openai.return_value
                .responses.parse.return_value
            )

            yield mock_retriever, mock_response


def test_valid_source_reference(
    rag_analysis,
    mocked_rag_dependencies
):

    mock_retriever, mock_response = (
        mocked_rag_dependencies
    )

    mock_response.output_parsed = rag_analysis

    result = analyse_incident_with_rag(INCIDENT)

    assert result.source_document_ids == ["KB-001"]

    mock_retriever.assert_called_once_with(
        INCIDENT,
        top_k=3
    )


def test_invalid_source_reference(
    rag_analysis,
    mocked_rag_dependencies
):

    _, mock_response = mocked_rag_dependencies

    mock_response.output_parsed = (
        rag_analysis.model_copy(
            update={"source_document_ids": ["KB-999"]}
        )
    )

    with pytest.raises(
        ValueError,
        match="Invalid knowledge base references"
    ):
        analyse_incident_with_rag(INCIDENT)


def test_missing_rag_output(
    mocked_rag_dependencies
):

    _, mock_response = mocked_rag_dependencies

    mock_response.output_parsed = None

    with pytest.raises(
        ValueError,
        match="No structured RAG response received"
    ):
        analyse_incident_with_rag(INCIDENT)