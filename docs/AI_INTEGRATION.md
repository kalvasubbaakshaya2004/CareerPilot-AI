
# CareerPilot AI - AI Integration

## 1. Overview

CareerPilot AI integrates generative artificial intelligence to provide personalized career guidance, resume analysis, interview preparation, job matching and learning recommendations.

The application uses a multi-provider architecture to reduce dependency on a single AI service.

## 2. AI Providers

| Provider | Priority | Purpose |
| --- | --- | --- |
| Groq | Primary | Default AI inference |
| OpenRouter | Secondary | Fallback AI inference |
| Google Gemini | Tertiary | Additional fallback |

Provider models and credentials are configurable through environment settings.

## 3. AI Orchestration Architecture

```mermaid
flowchart TD
    A[User Request] --> B[Spring Boot Service]
    B --> C[AI Career Service]
    C --> D[Prompt Construction]
    D --> E[Groq]
    E -->|Successful| H[Response Processing]
    E -->|Eligible Failure| F[OpenRouter]
    F -->|Successful| H
    F -->|Eligible Failure| G[Google Gemini]
    G -->|Successful| H
    G -->|Failure| I[Controlled Error Response]
    H --> J[Structured Response]
    J --> K[Application Service]
    K --> L[React Frontend]
```

## 4. AI-Powered Features

### Resume Studio

- Resume content analysis
- Estimated ATS compatibility score
- Strength and weakness identification
- Skill extraction
- Resume improvement suggestions
- Resume and job description comparison
- Missing skills and keyword identification
- Personalized tailoring recommendations

### AI Job Finder

- Resume-derived career profile extraction
- Education and experience identification
- Skill extraction
- Suitable role identification
- Personalized job recommendations

External job listings are retrieved from job sources rather than fabricated by the AI model.

The matching pipeline combines candidate information, normalized listings, eligibility filters and ranking logic.

### Mock Interview

- Resume-grounded interview questions
- Job description-based preparation
- Role-specific interview questions
- Adaptive difficulty
- Multiple question formats
- Progressive hints
- Follow-up questions
- Rubric-based answer evaluation
- Sample answers and actionable feedback
- Interview completion reports

### Interview Preparation Plans

- Personalized preparation schedules
- Weak-topic identification
- Role-specific revision tasks
- Interview readiness checklists
- Daily planner synchronization

### Skill Development and Career Roadmap

- Personalized learning roadmaps
- Skill improvement recommendations
- Learning milestones
- Practice suggestions

### Daily Planner

- AI-generated preparation tasks
- Personalized daily learning plans
- Task prioritization

### AI Career Assistant

- Career guidance
- Interview preparation assistance
- Technical learning support
- Resume improvement guidance
- Job search assistance

## 5. Provider Fallback Strategy

The AI orchestration layer supports:

- Configurable provider priority
- Bounded retry attempts
- Request timeout handling
- Transient error handling
- Provider fallback
- Structured response parsing

Eligible failures include temporary service unavailability, rate limiting and request timeouts.

If all configured providers fail, the application returns a controlled error instead of retrying indefinitely.

## 6. Structured AI Responses

AI prompts request structured output where appropriate.

The backend processes generated responses into application-specific data structures before returning results to the frontend.

Structured outputs support:

- Resume analysis results
- Resume comparison scores
- Interview questions
- Evaluation rubrics
- Learning roadmaps
- Preparation plans
- Daily planner tasks

AI-generated content is treated as potentially unreliable and should be reviewed by the user.

## 7. Interview Grounding and Attribution

Interview generation can incorporate:

- Selected resume content
- Target job role
- Job description
- Experience level
- Selected topics
- Question formats
- Previous interview performance

The database supports provider attribution, model attribution and prompt version tracking for relevant interview operations.

Concurrency lock fields help prevent duplicate generation and evaluation operations.

## 8. AI Configuration

AI credentials are configured through private environment variables.

| Variable | Purpose |
| --- | --- |
| GROQ_API_KEY | Groq authentication |
| OPENROUTER_API_KEY | OpenRouter authentication |
| GEMINI_API_KEY | Google Gemini authentication |

Refer to `.env.example` and the backend application configuration for supported model and provider settings.

Never commit actual API keys.

## 9. Security and Privacy

- AI provider credentials remain on the backend.
- The frontend communicates with CareerPilot REST APIs.
- AI endpoints are protected through application authentication and authorization.
- Rate limiting helps control excessive AI requests.
- User-owned records are isolated through authenticated ownership.
- Sensitive configuration is excluded from version control.

Resume text, job descriptions and other relevant user-provided content may be transmitted to external AI providers when generating personalized results.

Users should avoid submitting unnecessary sensitive information.

## 10. AI Testing

The project uses automated backend and frontend tests to verify AI-related workflows.

Mocked provider responses support repeatable testing without consuming live API quotas.

Live provider availability and response quality may vary independently of automated test results.

## 11. Limitations

- Free-tier API usage is subject to provider quotas.
- Model availability and pricing may change.
- AI-generated answers may contain inaccuracies.
- ATS scores are estimates, not official employer ATS results.
- Job recommendations do not guarantee eligibility or selection.
- External AI providers require network connectivity.
- AI assistance does not guarantee interview or employment outcomes.

## 12. Future Enhancements

- Local and offline AI model integration
- Retrieval-augmented generation
- AI response caching
- Provider usage analytics
- Prompt evaluation and monitoring
- Improved cost and token optimization
- Additional AI provider support

## Related Documentation

- [System Architecture](ARCHITECTURE.md)
- [API Reference](API_REFERENCE.md)
- [Database Design](DATABASE.md)
- [Production Operations](PRODUCTION_OPERATIONS.md)
