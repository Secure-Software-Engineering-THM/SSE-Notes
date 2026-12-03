## Summary

Descripe here the Changes and reason for the pull request.

## Review Checklist

Please check all applicable items before requesting review:

- [ ] **No `allowBuilds` expansion without justification:** If `pnpm-workspace.yaml` adds or modifies `allowBuilds`, a technical justification and explicit security review approval are included.
- [ ] **Lockfile diff reviewed:** All changes to `pnpm-lock.yaml` (and Gradle dependencies) have been inspected.
- [ ] **Cooldown exceptions documented:** Any exception to `minimumReleaseAge: 1440` (e.g., for an urgent CVE patch) is explicitly documented and peer-reviewed.
- [ ] **No unreviewed security lint suppressions:** Any inline `oxlint-disable*` comment suppressing security rules (`react/no-danger`, `react/no-danger-with-children`, ...) has written security justification.
- [ ] **No secrets or `.env*` files committed:** Verified that no credentials, tokens, private keys, or local environment files are included in the diff.
