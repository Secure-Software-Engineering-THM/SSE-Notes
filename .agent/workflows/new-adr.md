---
description: Creates a new Architecture Decision Record (ADR) in the docs/adr/ directory
---

1. **Inspect Context:** Check all existing files in `docs/adr/` to determine the next four-digit sequential number (e.g., `0004`) and read `docs/adr/0000-adr-template.md` as the mandatory structural template.
2. **Gather User Input:** Before drafting the ADR, ask the user which specific details, constraints, considered options, security considerations, or personal rationale they would like to contribute, and whether this decision supersedes an existing ADR. Wait for the user's response.
3. **Draft & Present for Review:** Using `docs/adr/0000-adr-template.md` and the user's input, prepare a complete draft tailored to the polyglot monorepo (`apps/web` with React/TypeScript, `apps/api` with Spring Boot/Java) — including the **Security Considerations** section. Output the proposed file path (`docs/adr/<NNNN>-<short-kebab-case-title>.md`) and the full Markdown content directly in the chat. **Do not create or modify any files yet.**
4. **Mandatory User Control & Iteration:** Ask the user to review the draft, verify the technical and security accuracy, and provide corrections or additions. If the user requests changes, revise the draft in the chat and repeat this review step until the user explicitly approves.
5. **Write Files After Approval:** Only after receiving explicit approval from the user:
   - Create `docs/adr/<NNNN>-<short-kebab-case-title>.md` with the approved content (setting `Status` to `Accepted` or `Proposed` as agreed).
   - If an existing ADR is superseded, update its `Status` field to `Superseded by [ADR <NNNN>](<NNNN>-<filename>.md)` and show the applied change.