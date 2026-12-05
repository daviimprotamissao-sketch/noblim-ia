# Security policy

## Secrets
- Never commit provider keys, signing material, passwords, access tokens, or private user data.
- Groq and other provider credentials are BYOK and must be encrypted with an Android Keystore-backed key.
- Release signing credentials belong in protected CI secrets, never in source control or the APK repository.

## Runtime safety
- Unknown tools and commands are denied by default.
- Tool execution must declare capabilities and require explicit user approval for sensitive actions.
- Do not expose arbitrary shell execution to an agent without a separately reviewed sandbox.
- Validate inputs at every trust boundary and treat tool output as untrusted data.

## Reporting
Please report vulnerabilities privately to the repository owner. Do not publish exploit details in public issues.
