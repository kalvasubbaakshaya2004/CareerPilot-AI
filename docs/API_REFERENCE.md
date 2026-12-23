
# CareerPilot AI - REST API Reference

## 1. Overview

CareerPilot AI exposes REST APIs through Spring Boot.

Local backend URL: `http://localhost:8080`

API prefix: `/api`

The API uses JSON for most requests and responses, with multipart form data for resume uploads.

## 2. Authentication and Security

Authentication uses HttpOnly JWT cookies.

Protected endpoints require an authenticated user session. State-changing requests must follow the application's CSRF protection requirements.

User-owned resources are accessed within the authenticated user's scope.

## 3. Authentication APIs

Base path: `/api/auth`

| Method | Endpoint | Description |
| --- | --- | --- |
| GET | /csrf | Retrieve CSRF token |
| POST | /register | Register a user |
| POST | /login | Authenticate a user |
| POST | /logout | End client session |
| GET | /me | Retrieve authenticated user |
| GET | /recovery-status | Check password recovery configuration |
| POST | /forgot-password | Request password reset |
| POST | /reset-password | Reset password |

## 4. User Profile APIs

Base path: `/api/profile`

| Method | Endpoint | Description |
| --- | --- | --- |
| GET | / | Retrieve user profile |
| PUT | / | Update user profile |

## 5. Dashboard APIs

Base path: `/api/dashboard`

| Method | Endpoint | Description |
| --- | --- | --- |
| GET | / | Retrieve aggregated career statistics |

## 6. Job Application APIs

Base path: `/api/jobs`

| Method | Endpoint | Description |
| --- | --- | --- |
| GET | / | List job applications |
| GET | /stats | Retrieve application statistics |
| GET | /{id} | Retrieve an application |
| POST | / | Create an application |
| PUT | /{id} | Update an application |
| PATCH | /{id}/status | Update application status |
| DELETE | /{id} | Delete an application |

## 7. Resume Studio APIs

Base path: `/api`

| Method | Endpoint | Description |
| --- | --- | --- |
| GET | /resumes | List resumes |
| GET | /resumes/{id} | Retrieve resume |
| POST | /resumes/upload | Upload resume using multipart form data |
| POST | /resumes | Create resume from text |
| POST | /resumes/{id}/analyze | Perform AI resume analysis |
| DELETE | /resumes/{id} | Delete resume |
| GET | /comparisons | List resume comparisons |
| POST | /comparisons | Compare resume with job description |

## 8. AI Job Finder APIs

Base path: `/api/job-finder`

| Method | Endpoint | Description |
| --- | --- | --- |
| POST | /extract-profile | Extract career profile from resume |
| GET | /profile | Retrieve job finder profile |
| PUT | /profile | Update job finder preferences |
| POST | /search | Search and match job listings |
| POST | /listings/{listingId}/save | Save listing |
| POST | /listings/{listingId}/dismiss | Dismiss listing |
| POST | /listings/{listingId}/restore | Restore dismissed listing |
| POST | /listings/{listingId}/track | Add listing to application tracker |

## 9. Mock Interview APIs

Base path: `/api/interviews`

| Method | Endpoint | Description |
| --- | --- | --- |
| GET | /catalog | Retrieve interview configuration catalog |
| GET | /sessions | List interview sessions |
| GET | /sessions/{id} | Retrieve session |
| GET | /sessions/{id}/report | Retrieve completion report |
| GET | /grounding-preview | Preview interview grounding context |
| POST | /sessions | Create interview session |
| POST | /sessions/{id}/next | Generate next question |
| POST | /sessions/{id}/complete | Complete session |
| POST | /questions/{questionId}/hint | Request progressive hint |
| POST | /questions/{questionId}/evaluate | Evaluate answer |
| DELETE | /sessions/{id} | Delete session |

## 10. Interview Analytics APIs

Base path: `/api/interviews`

| Method | Endpoint | Description |
| --- | --- | --- |
| GET | /analytics | Retrieve interview analytics |
| POST | /analytics/revision-task | Create revision task |
| POST | /analytics/track-skill | Track a skill requiring improvement |
| GET | /job-context | Retrieve job preparation context |

## 11. Interview Preparation Plan APIs

Base path: `/api/interviews`

| Method | Endpoint | Description |
| --- | --- | --- |
| GET | /prep-plans | List preparation plans |
| GET | /prep-plans/{id} | Retrieve preparation plan |
| POST | /prep-plans | Create preparation plan |
| POST | /prep-plans/{id}/regenerate | Regenerate preparation plan |
| PUT | /prep-plans/{id} | Update preparation plan |
| DELETE | /prep-plans/{id} | Delete preparation plan |
| POST | /prep-plans/{id}/tasks | Add preparation task |
| PUT | /prep-plans/{planId}/tasks/{taskId} | Update task |
| PATCH | /prep-plans/{planId}/tasks/{taskId}/toggle | Toggle task completion |
| DELETE | /prep-plans/{planId}/tasks/{taskId} | Delete task |
| POST | /prep-plans/{planId}/sync-planner | Synchronize tasks with daily planner |

## 12. Skill Development APIs

Base path: `/api/skills`

| Method | Endpoint | Description |
| --- | --- | --- |
| GET | / | List skills |
| POST | / | Create skill |
| PUT | /{id} | Update skill |
| DELETE | /{id} | Delete skill |
| GET | /{id}/logs | Retrieve learning logs |
| POST | /{id}/logs | Add learning log |
| POST | /{id}/roadmap | Generate AI learning roadmap |

## 13. Daily Planner APIs

Base path: `/api/planner`

| Method | Endpoint | Description |
| --- | --- | --- |
| GET | /tasks | Retrieve daily tasks |
| GET | /tasks/range | Retrieve tasks within date range |
| POST | /tasks | Create task |
| PUT | /tasks/{id} | Update task |
| PATCH | /tasks/{id}/toggle | Toggle task completion |
| DELETE | /tasks/{id} | Delete task |
| POST | /ai-plan | Generate AI preparation plan |

## 14. AI Assistant APIs

Base path: `/api/assistant`

| Method | Endpoint | Description |
| --- | --- | --- |
| POST | /chat | Interact with AI career assistant |

## 15. Common HTTP Status Codes

| Status | Meaning |
| --- | --- |
| 200 | Successful request |
| 201 | Resource created |
| 204 | Successful request without response body |
| 400 | Invalid request |
| 401 | Authentication required or invalid |
| 403 | Forbidden request or CSRF validation failure |
| 404 | Resource not found |
| 429 | Rate limit exceeded |
| 500 | Internal server error |

Actual response codes depend on the endpoint and exception handling.

## 16. API Implementation Summary

| Controller | Endpoints |
| --- | ---: |
| AuthController | 8 |
| ProfileController | 2 |
| DashboardController | 1 |
| JobApplicationController | 7 |
| ResumeController | 8 |
| JobFinderController | 8 |
| InterviewController | 11 |
| InterviewPhase4CController | 14 |
| SkillController | 7 |
| PlannerController | 7 |
| AssistantController | 1 |
| Total | 74 |

This reference documents controller-level route mappings.

Request parameters, validation constraints, response schemas, and endpoint-specific status codes are defined by the Java controllers, DTOs, and services.

## Related Documentation

- [System Architecture](ARCHITECTURE.md)
- [Database Design](DATABASE.md)
- [AI Integration](AI_INTEGRATION.md)
- [Production Operations](PRODUCTION_OPERATIONS.md)
