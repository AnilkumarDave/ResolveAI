from fastapi.testclient import TestClient
from unittest.mock import patch
from openai import OpenAIError

from main import app
from schemas import IncidentAnalysis

client = TestClient(app)


def test_health_check():
    response = client.get("/health")

    assert response.status_code == 200
    assert response.json()["status"] == "UP"
    assert response.json()["service"] == "resolveai-ai-service"


def test_valid_incident():

    mock_analysis = IncidentAnalysis(
        category="Network",
        severity="Medium",
        summary="VPN connectivity issue",
        troubleshooting_steps=[
            "Check internet connection",
            "Verify VPN configuration",
            "Restart VPN client"
        ],
        escalation_required=False
    )

    with patch(
        "main.analyse_incident_structured",
        return_value=mock_analysis
    ) as mock_ai:

        response = client.post(
            "/incidents/analyse",
            json={
                "description": "Employee cannot connect to VPN"
            }
        )

        assert response.status_code == 200

        analysis = response.json()["analysis"]

        assert analysis["category"] == "Network"
        assert analysis["severity"] == "Medium"
        assert analysis["summary"] == "VPN connectivity issue"
        assert len(analysis["troubleshooting_steps"]) == 3
        assert analysis["escalation_required"] is False

        mock_ai.assert_called_once_with(
            "Employee cannot connect to VPN"
        )


def test_empty_description():

    with patch("main.analyse_incident_structured") as mock_ai:

        response = client.post(
            "/incidents/analyse",
            json={"description": ""}
        )

        assert response.status_code == 422
        mock_ai.assert_not_called()


def test_missing_description():

    with patch("main.analyse_incident_structured") as mock_ai:

        response = client.post(
            "/incidents/analyse",
            json={}
        )

        assert response.status_code == 422
        mock_ai.assert_not_called()


def test_description_too_short():

    with patch("main.analyse_incident_structured") as mock_ai:

        response = client.post(
            "/incidents/analyse",
            json={"description": "VPN"}
        )

        assert response.status_code == 422
        mock_ai.assert_not_called()


def test_description_too_long():

    with patch("main.analyse_incident_structured") as mock_ai:

        response = client.post(
            "/incidents/analyse",
            json={"description": "A" * 2001}
        )

        assert response.status_code == 422
        mock_ai.assert_not_called()


def test_ai_service_failure():

    with patch(
        "main.analyse_incident_structured",
        side_effect=OpenAIError("Simulated API failure")
    ):

        response = client.post(
            "/incidents/analyse",
            json={"description": "Employee cannot access VPN"}
        )

        assert response.status_code == 502
        assert response.json()["detail"] == (
            "AI service is currently unavailable"
        )


def test_missing_structured_output():

    with patch(
        "main.analyse_incident_structured",
        side_effect=ValueError("No structured response")
    ):

        response = client.post(
            "/incidents/analyse",
            json={"description": "Employee cannot access VPN"}
        )

        assert response.status_code == 502