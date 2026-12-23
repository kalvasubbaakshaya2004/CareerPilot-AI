
# CareerPilot AI

### Your AI-Powered Personal Career Management Platform

CareerPilot AI is a full-stack career management application that helps job seekers discover relevant opportunities, manage applications, improve resumes, prepare for interviews, develop skills, and organize their career journey from a unified workspace.

Built using Java, Spring Boot, React, MySQL, and Generative AI.

![Java](https://img.shields.io/badge/Java-19-orange)
![Spring Boot](https://img.shields.io/badge/Spring%20Boot-3.3-green)
![React](https://img.shields.io/badge/React-Frontend-blue)
![MySQL](https://img.shields.io/badge/MySQL-9.3-blue)
![GenAI](https://img.shields.io/badge/Generative%20AI-Multi%20Provider-purple)
![Status](https://img.shields.io/badge/Status-Active%20Development-brightgreen)

## Overview

Managing job applications, resumes, interview preparation, and skill development across multiple platforms can be challenging.

CareerPilot AI brings these activities together into a personalized, intelligent, and responsive career management platform.

## Key Features

### 1. Career Dashboard

- Centralized career activity overview
- Job application statistics
- Application pipeline analytics
- Learning progress visualization
- Daily preparation insights

### 2. Job Application Tracker

- Create, update, search, and filter applications
- Interactive Kanban board and table views
- Track application status, deadlines, salary, and work mode
- Visualize application pipeline analytics

### 3. AI Resume Studio

- Upload PDF, DOCX, and TXT resumes
- AI-powered ATS scoring
- Resume strengths and improvement suggestions
- Skill extraction and keyword analysis
- Resume-to-job-description comparison
- Personalized resume tailoring recommendations

### 4. Resume-Based AI Job Finder

- Discover opportunities based on resume skills and preferences
- Support for multiple external job sources
- India and remote job discovery
- Job freshness and availability filters
- Resume-based relevance scoring
- Fresher and experience-level filtering
- Cached job listings and duplicate detection
- Save opportunities to the application tracker

### 5. AI Mock Interview

- Resume and job-role-based interview preparation
- Technical and behavioral questions
- Adaptive interview difficulty
- AI-powered answer evaluation
- Hints, feedback, and suggested answers
- Interview history and performance reports
- Personalized interview preparation plans

### 6. Skill Development

- Personalized skill matrix
- Skill proficiency tracking
- Learning activity logs
- Study-hour tracking
- AI-generated learning roadmaps
- Progress visualization

### 7. Career Roadmap and Daily Planner

- Personalized career preparation plans
- Daily task management
- Priority and category-based organization
- Task completion tracking
- AI-generated preparation schedules
- Weekly progress insights

### 8. AI Career Assistant

- Interactive AI-powered career guidance
- Personalized preparation suggestions
- Resume and interview guidance
- Skill development recommendations

### 9. Authentication and User Management

- User registration and login
- Secure password hashing
- Personalized onboarding
- User profile management
- Email-based password recovery
- User-specific data isolation

### 10. Responsive User Experience

- Modern React-based interface
- Light and dark themes
- Mobile-responsive layouts
- Interactive charts and visualizations
- Accessible navigation
- Route-based lazy loading
- Loading, empty, and error states

## Technology Stack

| Layer | Technologies |
| --- | --- |
| Frontend | React, Vite, JavaScript, HTML, CSS |
| Visualization | Recharts |
| Backend | Java 19, Spring Boot 3.3 |
| API | REST APIs, Spring MVC |
| Database | MySQL 9.3 |
| ORM | Spring Data JPA, Hibernate |
| Database Migration | Flyway |
| Authentication | Spring Security, JWT, BCrypt |
| Generative AI | Groq, OpenRouter, Google Gemini |
| Document Processing | Apache PDFBox, Apache POI |
| Email | Spring Mail, SMTP |
| Backend Testing | JUnit 5, MockMvc, H2 |
| Frontend Testing | Vitest, React Testing Library |
| Browser Testing | Playwright |
| Version Control | Git, GitHub |
| Development Environment | Visual Studio Code |

## System Architecture

```mermaid
flowchart TD
    U[User] --> R[React Frontend]
    R --> API[Spring Boot REST API]
    API --> SEC[Spring Security]
    SEC --> S[Application Services]
    S --> DB[(MySQL Database)]
    S --> AI[AI Provider Orchestration]
    S --> J[External Job Sources]
    S --> M[SMTP Email Service]
    AI --> G[Groq]
    AI --> O[OpenRouter]
    AI --> GE[Google Gemini]
    F[Flyway Migrations] --> DB
```

## Multi-Provider AI Architecture

CareerPilot AI uses a multi-provider AI integration strategy to improve reliability and reduce dependency on a single AI provider.

```mermaid
flowchart TD
    A[AI Request] --> B[Groq - Primary]
    B -->|Success| E[Structured AI Response]
    B -->|Eligible Failure| C[OpenRouter - Fallback]
    C -->|Success| E
    C -->|Eligible Failure| D[Gemini - Fallback]
    D -->|Success| E
    D -->|Failure| F[Handled Error Response]
```

The AI integration supports:

- Automatic provider fallback
- Bounded retry mechanisms
- Request timeout handling
- Rate-limit handling
- Structured response processing
- Graceful error handling

Provider availability, model availability, and usage limits depend on the configured services.

## Security

CareerPilot AI implements application-level security measures including:

- Spring Security authentication
- BCrypt password hashing
- HttpOnly JWT authentication cookies
- CSRF protection
- Configurable CORS policies
- User-specific data isolation
- API rate limiting
- Secure password reset tokens
- Password reset session invalidation
- File upload validation
- Production configuration validation
- Environment-based credential management
- Security response headers

Sensitive credentials are excluded from version control.

## Project Structure

```text
CareerPilot-AI/
|
|-- backend/
|   |-- src/main/java/com/careerpilot/
|   |   |-- ai/
|   |   |-- assistant/
|   |   |-- dashboard/
|   |   |-- interview/
|   |   |-- job/
|   |   |-- jobfinder/
|   |   |-- mail/
|   |   |-- planner/
|   |   |-- resume/
|   |   |-- security/
|   |   |-- skill/
|   |   |-- user/
|   |-- src/main/resources/
|   |-- src/test/
|   |-- pom.xml
|
|-- frontend-react/
|   |-- public/
|   |-- src/
|   |   |-- components/
|   |   |-- context/
|   |   |-- pages/
|   |   |-- services/
|   |   |-- styles/
|   |   |-- test/
|   |-- package.json
|
|-- frontend/             # Legacy Streamlit prototype
|-- database/
|-- docs/
|-- scripts/
|-- .env.example
|-- .gitignore
|-- README.md
```

## Getting Started

### Prerequisites

Install the following:

- Java JDK 19
- Node.js and npm
- MySQL Server
- Git
- Visual Studio Code or another IDE
- At least one supported AI provider API key

The project includes the Maven Wrapper.

### 1. Configure Environment Variables

From the project root:

```powershell
Copy-Item .env.example .env
```

Configure the required values using the environment template.

Important configuration includes:

| Variable | Purpose |
| --- | --- |
| DB_USERNAME | MySQL username |
| DB_PASSWORD | MySQL password |
| JWT_SECRET | Authentication signing secret |
| GROQ_API_KEY | Primary AI provider |
| OPENROUTER_API_KEY | Fallback AI provider |
| GEMINI_API_KEY | Fallback AI provider |
| MAIL_ENABLED | Enable email functionality |
| SPRING_MAIL_USERNAME | SMTP username |
| SPRING_MAIL_PASSWORD | SMTP credentials |
| FRONTEND_BASE_URL | Frontend application URL |

Never commit the actual `.env` file.

AI provider keys can be obtained from:

- [Groq Console](https://console.groq.com/keys)
- [OpenRouter](https://openrouter.ai/keys)
- [Google AI Studio](https://aistudio.google.com/apikey)

### 2. Initialize the Database

Start MySQL Server and configure the application database.

For a new local installation, use the database setup helper:

```powershell
.\scripts\setup-db.ps1
```

Review the script before running it against an existing database.

Flyway manages database schema migrations.

### 3. Start the Backend

From the project root:

```powershell
.\scripts\start-backend.ps1
```

Backend URL:

```text
http://localhost:8080
```

### 4. Start the React Frontend

Open a separate terminal:

```powershell
cd frontend-react
npm.cmd ci
npm.cmd run dev
```

Frontend URL:

```text
http://localhost:5173
```

The React frontend is the primary application interface.

The original Streamlit implementation is retained as a legacy prototype.

## Testing

### Backend Tests

```powershell
cd backend
.\mvnw.cmd test
```

### Frontend Tests

```powershell
cd frontend-react
npm.cmd run test -- --run
```

### Production Frontend Build

```powershell
cd frontend-react
npm.cmd run build
```

Testing covers:

- Authentication and authorization
- Password recovery
- User data isolation
- Job application management
- Resume analysis workflows
- AI provider fallback
- Job Finder filtering and caching
- Mock interview workflows
- Skill and planner management
- Responsive layouts
- Frontend interaction and API integration

## Application Screenshots

Desktop and mobile application screenshots will be added after documentation review.

## Production Configuration

Production configuration includes:

- HTTPS-compatible authentication cookies
- Explicit CORS configuration
- Environment-based secrets
- Production startup validation
- Health monitoring
- Database connection pooling
- Configurable SMTP integration
- Graceful application shutdown

For more information, refer to:

[Production Operations Guide](docs/PRODUCTION_OPERATIONS.md)

## Current Limitations

- AI functionality depends on external provider availability and usage limits.
- External job listings may be delayed, incomplete, or unavailable.
- Job availability should be confirmed on the original employer website.
- In-memory rate limiting is intended for single-instance operation.
- Cloud deployment and PWA installation are planned enhancements.

## Future Enhancements

- Cloud deployment
- Progressive Web App support
- Mobile home-screen installation
- Automated CI/CD pipelines
- Distributed rate limiting
- Enhanced notifications
- Advanced career analytics

## Author

**Kalva Subba Akshaya**

CareerPilot AI is developed as a personal full-stack and Generative AI engineering project, combining software development, intelligent automation, and career management.

---

**CareerPilot AI — Plan. Prepare. Progress.**
