# ResolveAI - Architecture and MVP Design

## Problem Statement
Organisations spend significant time investigating IT
support requests and cybersecurity incidents manually.

## Target Users
- Employees
- IT support engineers
- Security analysts
- Administrators

## Architecture
Frontend -> Spring Boot -> FastAPI AI Service
FastAPI -> LLM API
FastAPI -> PostgreSQL and pgvector
Approved agent actions -> MCP -> Jira
Application deployment -> AWS EC2 and Docker

## MVP Requirements
- Secure user authentication and authorization
- IT and security incident submission
- AI incident classification
- RAG-based recommendations with citations
- Agentic AI workflows
- Human-approved Jira ticket creation
- Incident history and audit logging
- Automated functional, API and AI testing
- DevSecOps pipeline
- Live AWS deployment using HTTPS

## Future Enhancements
- Kubernetes
- Jenkins pipeline
- Argo CD
- Voice assistant
- Advanced incident analytics

## Security Threat Model - STRIDE

| Threat | Planned Control |
|---|---|
| Spoofing | Authentication |
| Tampering | Authorization and input validation |
| Repudiation | Audit logging |
| Information Disclosure | Data access controls and secrets management |
| Denial of Service | Rate limits and timeouts |
| Elevation of Privilege | RBAC and backend permission checks |

## AI Security Requirements
- Treat user input and retrieved documents as untrusted
- Validate structured AI responses
- Detect and test prompt injection attempts
- Restrict AI tool permissions
- Require human approval for external actions
- Prevent sensitive data disclosure
- Enforce token and request limits
- Use synthetic company data

## Testing Strategy
- Spring Boot and Python unit tests
- REST Assured API tests
- Selenium UI tests
- Cucumber BDD acceptance tests
- AI accuracy and retrieval evaluation
- AI adversarial and security testing
- Dependency and container scanning

## Deployment Requirements
- AWS EC2
- S3 document storage
- Persistent database storage
- Docker Compose
- Terraform
- GitHub Actions
- HTTPS
- Restricted network access

## Status
Architecture approved as initial MVP design.
Implementation is in progress.

## RAI-2 Phase 1 backend

The Java backend exposes `POST /api/incidents/analyse` and versioned
`/api/ticket-previews` endpoints for creating, retrieving, editing,
approving or rejecting previews. `POST /api/ticket-previews/{id}/create`
requires an `Idempotency-Key` header and the approved version. Only the
preview owner may approve or submit it. Editing invalidates approval; a
creation claim freezes the preview. Creation is currently disabled by
the production Jira gateway.

The configured JWT issuer must be HTTPS. `JWT_ISSUER_URI` and
`JWT_AUDIENCE` are required; `JWT_SUBJECT_CLAIM` and `JWT_ROLES_CLAIM`
select the subject and array-of-roles claims. Only `ANALYST` and `ADMIN`
roles can access the API. Identity provider setup is a deployment
dependency; missing configuration fails closed. Requests authenticate
only through the Authorization Bearer header. Sessions, form login,
HTTP Basic, and token cookies are not authentication methods.

CSRF protection remains enabled except for `/api/**`. That exemption is
limited to the stateless, Bearer-header-only API; any future
cookie-authenticated endpoint must not inherit it. The Python service
must remain private and protected by an authenticated service boundary
before production deployment.

Flyway owns the workflow schema. `DATABASE_URL`, `DATABASE_USERNAME`,
and `DATABASE_PASSWORD` must be explicitly configured for a dedicated
workflow database. Migrations are disabled by default; enable
`FLYWAY_ENABLED=true` only after verifying the target database. Never
automatically baseline or migrate the knowledge database. An existing
non-empty database without Flyway history requires a reviewed backup and
explicit Flyway baseline at version `0` before applying migration V1.
Configure Jira field mapping through the environment variables in
`application.properties`.

The Java AI client limits responses to 64 KiB, summaries to 4,000
characters, each troubleshooting step to 2,000 characters, each source
ID to 256 characters, and each list to 50 entries. The Python schema
does not impose these maxima, so larger otherwise valid Python responses
are rejected by Java. Ticket preview summaries remain limited to 255
characters.

Creation attempts are committed before dispatch. An ambiguous response
is stored as `UNKNOWN`, and a crash can leave `CREATING`; neither state
is retried automatically. Jira reconciliation and an application MCP
integration are deferred, so these states require operator investigation
and no live Jira ticket can yet be created. Drafts contain incident data;
retention, access controls and encryption at rest require deployment
policy. Audit records omit ticket and incident content.

RAI-2 coverage: AC-01 and AC-02 have backend support (the React review
screen remains future work); AC-03, AC-06 and AC-08 have backend
enforcement; AC-04 and AC-05 are testable only with a mocked Jira
gateway; AC-07 prevents blind retry but reconciliation is not yet
implemented. These are Phase 1 limitations, not completion claims.
