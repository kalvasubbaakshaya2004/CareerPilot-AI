
# CareerPilot AI - System Architecture

## 1. Overview

CareerPilot AI is a full-stack, AI-powered personal career management application designed to help users manage job applications, improve resumes, prepare for interviews, develop skills and organize career preparation.

The application follows a layered client-server architecture with a React frontend, Spring Boot backend, MySQL database and external AI provider integrations.

## 2. High-Level Architecture

```mermaid
flowchart TD
    U[User - Desktop or Mobile] --> F[React Frontend]
    F -->|REST API| B[Spring Boot Backend]
    B --> S[Spring Security]
    S --> C[REST Controllers]
    C --> L[Business Services]
    L --> R[Spring Data JPA]
    R --> D[(MySQL Database)]
    L --> A[AI Orchestration Layer]
    A --> G[Groq]
    A --> O[OpenRouter]
    A --> M[Google Gemini]
    L --> J[External Job Sources]
    L --> E[SMTP Email Service]
    V[Flyway Migrations] --> D
```

## 3. Technology Stack

| Layer | Technology |
| --- | --- |
| Frontend | React 18 |
| Build Tool | Vite |
| Routing | React Router |
| Styling | CSS |
| Animations | Framer Motion |
| Icons | Lucide React |
| Data Visualization | Recharts |
| Backend | Java 19 and Spring Boot 3.3 |
| REST APIs | Spring Web |
| Security | Spring Security, JWT, BCrypt |
| ORM | Spring Data JPA and Hibernate |
| Database | MySQL |
| Database Migrations | Flyway |
| Generative AI | Groq, OpenRouter, Google Gemini |
| Email | SMTP |
| Backend Testing | JUnit and Spring Boot Test |
| Frontend Testing | Vitest and React Testing Library |
| Version Control | Git and GitHub |

## 4. Frontend Architecture

The frontend is implemented as a React single-page application.

### Responsibilities

- User authentication and registration
- Personalized onboarding
- Protected application routes
- Dashboard and analytics
- Job application management
- Resume analysis and comparison
- Job discovery and recommendations
- Interactive mock interviews
- Interview preparation plans
- Skill development and learning roadmaps
- Daily preparation planning
- AI career assistant
- User settings
- Light and dark themes
- Responsive desktop and mobile layouts

### Frontend Design

The frontend uses reusable components, shared authentication and theme state, centralized API communication and modular application pages.

Route-level lazy loading and code splitting help reduce the initial JavaScript bundle size.

## 5. Backend Architecture

The Spring Boot backend follows a layered architecture.

```mermaid
flowchart TD
    A[HTTP Request] --> B[Security Filters]
    B --> C[REST Controller]
    C --> D[Service Layer]
    D --> E[Repository Layer]
    E --> F[(MySQL)]
    D --> G[External Integrations]
    G --> H[AI Providers]
    G --> I[Job Sources]
    G --> J[Email Service]
```

### Controller Layer

Handles REST requests, input validation and response construction.

### Service Layer

Implements business logic, user ownership checks, AI orchestration, job matching and application workflows.

### Repository Layer

Uses Spring Data JPA to perform database operations.

### Entity Layer

Represents persistent application data and database relationships.

### DTO Layer

Defines structured request and response objects for communication between the frontend and backend.

## 6. Application Modules

| Module | Responsibility |
| --- | --- |
| Authentication | Registration, login, logout and password recovery |
| User Profile | Education, skills, experience and career preferences |
| Dashboard | Career progress and aggregated analytics |
| Job Applications | Application tracking and status management |
| Resume Studio | Resume analysis and job description comparison |
| AI Job Finder | Resume-based job discovery and recommendations |
| Mock Interview | Adaptive questions and answer evaluation |
| Interview Analytics | Performance analysis and improvement tracking |
| Interview Preparation | Personalized preparation plans |
| Skill Development | Skill tracking and learning logs |
| Career Roadmap | AI-generated learning roadmaps |
| Daily Planner | Daily preparation tasks and scheduling |
| AI Assistant | Interactive career guidance |

## 7. Authentication Architecture

CareerPilot AI uses Spring Security with JWT-based authentication.

```mermaid
sequenceDiagram
    participant U as User
    participant F as React Frontend
    participant B as Spring Boot
    participant D as MySQL

    U->>F: Enter login credentials
    F->>B: Login request with CSRF token
    B->>D: Retrieve user account
    D-->>B: User record
    B->>B: Verify BCrypt password
    B-->>F: Set HttpOnly JWT cookie
    F->>B: Authenticated API request
    B->>B: Validate JWT and ownership
    B-->>F: Protected resource
```

### Security Features

- BCrypt password hashing
- HttpOnly JWT authentication cookies
- CSRF protection
- Configurable CORS policies
- User-specific resource ownership
- API rate limiting
- Secure production configuration
- Security response headers
- Resume upload validation
- Password recovery using expiring single-use tokens
- JWT invalidation after password reset
- Environment-based secret management

## 8. AI Integration Architecture

The application uses multiple AI providers through a centralized orchestration layer.

```mermaid
flowchart TD
    A[AI Feature Request] --> B[AI Career Service]
    B --> C[Groq - Primary]
    C -->|Success| F[Structured Response]
    C -->|Eligible Failure| D[OpenRouter - Fallback]
    D -->|Success| F
    D -->|Eligible Failure| E[Gemini - Fallback]
    E -->|Success| F
    E -->|Failure| G[Controlled Error]
    F --> H[Application Module]
```

AI credentials and model configurations are managed through backend environment settings.

## 9. AI Job Finder Architecture

```mermaid
flowchart TD
    A[Selected Resume] --> B[Profile Extraction]
    B --> C[Candidate Profile]
    D[External Job Sources] --> E[Source Adapters]
    E --> F[Listing Normalization]
    F --> G[Deduplication]
    G --> H[(Job Listing Cache)]
    H --> I[Eligibility Filtering]
    C --> I
    I --> J[Job Matching and Ranking]
    J --> K[Recommended Jobs]
    K --> L[Save or Dismiss]
    K --> M[Application Tracker]
```

The Job Finder combines resume-derived information with externally retrieved job listings.

Its processing pipeline supports:

- External source integration
- Listing normalization
- Duplicate detection
- Cached job retrieval
- Bounded live refresh
- Job availability tracking
- Experience and location filtering
- Resume-based matching
- User-specific listing actions
- Application tracker integration

## 10. Database Architecture

MySQL provides persistent relational storage.

The database supports:

- User accounts and profiles
- Job applications
- Resume records and comparisons
- Interview sessions and questions
- Skills and learning logs
- Planner tasks
- Job Finder profiles and listings
- Job Finder user actions
- Interview preparation plans and tasks
- Password recovery tokens

Flyway manages versioned database migrations.

The current migration history includes V1 through V7.

Refer to DATABASE.md for the entity relationship diagram and table descriptions.

## 11. Environment Configuration

The application supports separate development and production configurations.

### Development

- React development server on port 5173
- Spring Boot backend on port 8080
- Local MySQL database
- Environment-based AI credentials
- Local application testing

### Production

- HTTPS communication
- Secure authentication cookies
- Restricted CORS configuration
- Environment-based secrets
- Database backups
- Health monitoring
- Production configuration validation

Production hosting is planned as a separate deployment phase.

## 12. Planned Deployment Architecture

```mermaid
flowchart TD
    A[Desktop or Mobile Browser] -->|HTTPS| B[Hosting or Reverse Proxy]
    B --> C[React Production Build]
    B --> D[Spring Boot Backend]
    D --> E[(Persistent MySQL Database)]
    D --> F[External AI Providers]
    D --> G[External Job Sources]
    D --> H[SMTP Email Provider]
```

The final hosting provider and infrastructure configuration will be selected during deployment.

## 13. Testing and Quality Assurance

The application includes:

- Backend unit and integration tests
- Frontend component tests
- Authentication and authorization tests
- AI workflow tests
- Job Finder tests
- Database migration verification
- Browser-based workflow testing
- Responsive layout verification
- Production frontend build verification

## 14. Architectural Limitations

- External AI providers have usage quotas.
- Job listing availability depends on external sources.
- The current in-memory rate limiter is designed for single-instance deployment.
- AI-generated content requires user verification.
- Cloud deployment and PWA installation are planned future phases.

## 15. Related Documentation

- [REST API Reference](API_REFERENCE.md)
- [Database Design](DATABASE.md)
- [AI Integration](AI_INTEGRATION.md)
- [Production Operations](PRODUCTION_OPERATIONS.md)
