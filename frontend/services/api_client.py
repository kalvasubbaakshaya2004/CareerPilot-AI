from __future__ import annotations

from typing import Any, Dict, List, Optional
import requests

from config import AI_REQUEST_TIMEOUT, BACKEND_URL, REQUEST_TIMEOUT


class ApiClientError(Exception):
    def __init__(self, message: str, status_code: Optional[int] = None, field_errors: Optional[Dict[str, str]] = None):
        super().__init__(message)
        self.message = message
        self.status_code = status_code
        self.field_errors = field_errors or {}


class CareerPilotClient:
    def __init__(
        self,
        base_url: str = BACKEND_URL,
        timeout: int = REQUEST_TIMEOUT,
        ai_timeout: int = AI_REQUEST_TIMEOUT,
    ):
        self.base_url = base_url.rstrip("/")
        self.timeout = timeout
        self.ai_timeout = ai_timeout

    def _request(self, method: str, path: str, **kwargs) -> Any:
        url = f"{self.base_url}{path}"
        kwargs.setdefault("timeout", self.timeout)
        try:
            resp = requests.request(method, url, **kwargs)
        except requests.RequestException as exc:
            raise ApiClientError(
                f"Cannot reach CareerPilot backend at {self.base_url}. Ensure the Spring Boot server is running."
            ) from exc

        if resp.status_code >= 400:
            message = f"Request failed with status {resp.status_code}"
            field_errors: Dict[str, str] = {}
            try:
                data = resp.json()
                message = data.get("message") or data.get("error") or message
                field_errors = data.get("fieldErrors") or {}
            except ValueError:
                if resp.text:
                    message = resp.text[:300]
            raise ApiClientError(message, status_code=resp.status_code, field_errors=field_errors)

        if resp.status_code == 204 or not resp.content:
            return None
        return resp.json()

    # --- Health & Dashboard ---
    def health(self) -> Dict[str, Any]:
        return self._request("GET", "/actuator/health", timeout=5)

    def get_dashboard(self) -> Dict[str, Any]:
        return self._request("GET", "/api/dashboard")

    # --- Feature 1: Job Applications ---
    def list_jobs(self, status: Optional[str] = None, search: Optional[str] = None) -> List[Dict[str, Any]]:
        params: Dict[str, str] = {}
        if status and status != "ALL":
            params["status"] = status
        if search and search.strip():
            params["search"] = search.strip()
        return self._request("GET", "/api/jobs", params=params)

    def create_job(self, payload: Dict[str, Any]) -> Dict[str, Any]:
        return self._request("POST", "/api/jobs", json=payload)

    def update_job(self, job_id: int, payload: Dict[str, Any]) -> Dict[str, Any]:
        return self._request("PUT", f"/api/jobs/{job_id}", json=payload)

    def update_job_status(self, job_id: int, status: str) -> Dict[str, Any]:
        return self._request("PATCH", f"/api/jobs/{job_id}/status", json={"status": status})

    def delete_job(self, job_id: int) -> None:
        self._request("DELETE", f"/api/jobs/{job_id}")

    def get_job_stats(self) -> Dict[str, Any]:
        return self._request("GET", "/api/jobs/stats")

    # --- Feature 2: Resume Upload & AI Analysis ---
    def list_resumes(self) -> List[Dict[str, Any]]:
        return self._request("GET", "/api/resumes")

    def upload_resume(self, file_bytes: bytes, filename: str, content_type: str, title: Optional[str] = None) -> Dict[str, Any]:
        files = {"file": (filename, file_bytes, content_type or "application/octet-stream")}
        params = {"title": title.strip()} if title and title.strip() else {}
        return self._request("POST", "/api/resumes/upload", files=files, params=params)

    def create_resume_text(self, title: str, text: str) -> Dict[str, Any]:
        return self._request("POST", "/api/resumes", json={"title": title, "text": text})

    def analyze_resume(self, resume_id: int, target_role: Optional[str] = None) -> Dict[str, Any]:
        body = {"targetRole": target_role} if target_role and target_role.strip() else {}
        return self._request("POST", f"/api/resumes/{resume_id}/analyze", json=body, timeout=self.ai_timeout)

    def delete_resume(self, resume_id: int) -> None:
        self._request("DELETE", f"/api/resumes/{resume_id}")

    # --- Feature 3: Resume vs Job Description Comparison ---
    def list_comparisons(self) -> List[Dict[str, Any]]:
        return self._request("GET", "/api/comparisons")

    def compare_resume_jd(self, payload: Dict[str, Any]) -> Dict[str, Any]:
        return self._request("POST", "/api/comparisons", json=payload, timeout=self.ai_timeout)

    # --- Feature 4: AI Interview Preparation ---
    def list_interview_sessions(self) -> List[Dict[str, Any]]:
        return self._request("GET", "/api/interviews/sessions")

    def get_interview_session(self, session_id: int) -> Dict[str, Any]:
        return self._request("GET", f"/api/interviews/sessions/{session_id}")

    def create_interview_session(self, payload: Dict[str, Any]) -> Dict[str, Any]:
        return self._request("POST", "/api/interviews/sessions", json=payload, timeout=self.ai_timeout)

    def evaluate_answer(self, question_id: int, answer: str) -> Dict[str, Any]:
        return self._request("POST", f"/api/interviews/questions/{question_id}/evaluate", json={"answer": answer}, timeout=self.ai_timeout)

    def delete_interview_session(self, session_id: int) -> None:
        self._request("DELETE", f"/api/interviews/sessions/{session_id}")

    # --- Feature 5: Skills & Learning Tracker ---
    def list_skills(self, category: Optional[str] = None) -> List[Dict[str, Any]]:
        params = {"category": category} if category and category != "ALL" else {}
        return self._request("GET", "/api/skills", params=params)

    def create_skill(self, payload: Dict[str, Any]) -> Dict[str, Any]:
        return self._request("POST", "/api/skills", json=payload)

    def update_skill(self, skill_id: int, payload: Dict[str, Any]) -> Dict[str, Any]:
        return self._request("PUT", f"/api/skills/{skill_id}", json=payload)

    def delete_skill(self, skill_id: int) -> None:
        self._request("DELETE", f"/api/skills/{skill_id}")

    def list_skill_logs(self, skill_id: int) -> List[Dict[str, Any]]:
        return self._request("GET", f"/api/skills/{skill_id}/logs")

    def add_skill_log(self, skill_id: int, payload: Dict[str, Any]) -> Dict[str, Any]:
        return self._request("POST", f"/api/skills/{skill_id}/logs", json=payload)

    def generate_skill_roadmap(self, skill_id: int) -> Dict[str, Any]:
        return self._request("POST", f"/api/skills/{skill_id}/roadmap", timeout=self.ai_timeout)

    # --- Feature 6: Daily Job Prep Planner ---
    def list_planner_tasks(self, task_date: str) -> List[Dict[str, Any]]:
        return self._request("GET", "/api/planner/tasks", params={"date": task_date})

    def create_planner_task(self, payload: Dict[str, Any]) -> Dict[str, Any]:
        return self._request("POST", "/api/planner/tasks", json=payload)

    def toggle_planner_task(self, task_id: int) -> Dict[str, Any]:
        return self._request("PATCH", f"/api/planner/tasks/{task_id}/toggle")

    def delete_planner_task(self, task_id: int) -> None:
        self._request("DELETE", f"/api/planner/tasks/{task_id}")

    def generate_ai_plan(self, payload: Dict[str, Any]) -> List[Dict[str, Any]]:
        return self._request("POST", "/api/planner/ai-plan", json=payload, timeout=self.ai_timeout)

