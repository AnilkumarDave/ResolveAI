# Suspicious Login and Account Compromise Procedure

## Document Control

- Document ID: KB-005
- Version: 1.0
- Organisation: ResolveAI
- Document Owner: Security Operations Manager
- Classification: Internal
- Status: Draft
- Review Frequency: Annually

## Related Company Policies

- POL-003: Password and Authentication Policy
- POL-005: Cybersecurity Incident Response Policy
- POL-006: Data Protection and Privacy Policy
- POL-008: Access Control Policy
- POL-009: Logging and Monitoring Policy

## Regulatory and Security References

- UK GDPR: Articles 5, 32, 33 and 34, where applicable
- Computer Misuse Act 1990
- ISO/IEC 27001:2022
- NCSC Cybersecurity Guidance

## 1. Purpose

Detect and respond to suspicious authentication activity
and potential unauthorised account access.

## 2. Scope

Applies to corporate accounts, cloud services,
business applications and privileged access systems.

## 3. Common Indicators

- Login attempts from unfamiliar locations
- Unexpected MFA notifications
- Authentication attempts from unknown devices
- Repeated failed login attempts
- Unexpected account configuration changes
- Unrecognised successful authentication activity

## 4. Incident Response Procedure

1. Report suspicious activity to Security Operations.
2. Review account activity using the official company portal.
3. Reject unexpected MFA approval requests.
4. Preserve relevant authentication alerts.
5. Follow authorised instructions to secure the account.
6. Allow authorised security personnel to investigate.
7. Confirm that unauthorised access has been addressed.

## 5. Security Requirements

- Never approve unexpected authentication requests.
- Never request user passwords or MFA codes.
- Never disable MFA to resolve suspicious activity.
- Never perform unauthorised account modifications.
- Restrict access to authentication logs.

## 6. Priority Classification

- P3: Suspicious unsuccessful login attempts.
- P2: Confirmed unauthorised access or privileged-account risk.
- P1: Critical privileged-account compromise or widespread impact.

Final severity must consider privilege, business impact,
data exposure and the extent of confirmed compromise.

## 7. Escalation

Escalate suspicious authentication activity to
Security Operations.

Refer account recovery actions to Identity and Access Management.

Potential personal data breaches must be referred to the
designated data protection representative.

## 8. Evidence and Audit Requirements

Record relevant authentication alerts, timestamps,
affected accounts and approved investigation actions.

Minimise personal information and restrict access to evidence.

## 9. Resolution Criteria

Security Operations confirms that unauthorised account
access has been addressed and appropriate protections restored.

Record the final incident outcome and recommendations.