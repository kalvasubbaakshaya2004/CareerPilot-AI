import sys
from pathlib import Path
from unittest.mock import MagicMock, patch

import pytest
import requests

FRONTEND_DIR = Path(__file__).resolve().parent.parent
if str(FRONTEND_DIR) not in sys.path:
    sys.path.insert(0, str(FRONTEND_DIR))

from services.api_client import ApiClientError, CareerPilotClient  # noqa: E402


def test_list_jobs_sends_filters():
    client = CareerPilotClient(base_url="http://localhost:8080")
    mock_resp = MagicMock()
    mock_resp.status_code = 200
    mock_resp.content = b'[{"id": 1, "company": "Acme"}]'
    mock_resp.json.return_value = [{"id": 1, "company": "Acme"}]

    with patch("services.api_client.requests.request", return_value=mock_resp) as mock_req:
        jobs = client.list_jobs(status="APPLIED", search="Acme")

    assert len(jobs) == 1
    assert jobs[0]["company"] == "Acme"
    mock_req.assert_called_once_with(
        "GET",
        "http://localhost:8080/api/jobs",
        params={"status": "APPLIED", "search": "Acme"},
        timeout=50,
    )


def test_raises_api_client_error_with_field_errors():
    client = CareerPilotClient(base_url="http://localhost:8080")
    mock_resp = MagicMock()
    mock_resp.status_code = 400
    mock_resp.json.return_value = {
        "message": "One or more input fields are invalid.",
        "fieldErrors": {"company": "Company name is required"},
    }

    with patch("services.api_client.requests.request", return_value=mock_resp):
        with pytest.raises(ApiClientError) as exc_info:
            client.create_job({"company": ""})

    assert exc_info.value.status_code == 400
    assert exc_info.value.field_errors["company"] == "Company name is required"


def test_connection_error_raises_helpful_message():
    client = CareerPilotClient(base_url="http://localhost:8080")
    with patch("services.api_client.requests.request", side_effect=requests.ConnectionError("refused")):
        with pytest.raises(ApiClientError) as exc_info:
            client.health()

    assert "Cannot reach CareerPilot backend" in exc_info.value.message


def test_ai_endpoints_use_extended_ai_timeout():
    client = CareerPilotClient(base_url="http://localhost:8080")
    mock_resp = MagicMock()
    mock_resp.status_code = 200
    mock_resp.content = b'{"id": 1}'
    mock_resp.json.return_value = {"id": 1}

    with patch("services.api_client.requests.request", return_value=mock_resp) as mock_req:
        client.analyze_resume(1, "Backend Engineer")
        client.compare_resume_jd({"resumeId": 1, "jobDescription": "Java Spring Boot developer role"})
        client.create_interview_session({"targetRole": "Backend"})
        client.evaluate_answer(10, "Spring uses proxies")
        client.generate_skill_roadmap(5)
        client.generate_ai_plan({"availableHours": 3})

    assert mock_req.call_count == 6
    for call in mock_req.call_args_list:
        assert call.kwargs["timeout"] == 150

