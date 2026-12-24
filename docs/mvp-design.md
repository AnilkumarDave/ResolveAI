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
