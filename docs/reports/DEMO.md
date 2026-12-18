# Five local walkthroughs

Use a disposable test organization. The console has no preset credentials. The automated equivalents are in tests/integration.

1. **Access control.** Register a user and create an organization and project. Add a second user with the responder role. Grant project membership separately. Confirm the second account can see the assigned project. Check the audit list for the change.
2. **Model drift.** Follow [the synthetic example](../api/MONITORING.md). Open the lab project and compare stable and shifted windows in Monitoring. Open the resulting incident and match its evidence to the shifted report. These observations are synthetic. Do not infer production accuracy.
3. **Context and evidence.** Add a shared runbook and a personal note. Investigate the incident with a specific question about distribution change. Inspect the recorded tools, evidence IDs and retrieved documents. Confirm the personal note is absent. Download the report. Treat hypotheses as leads.
4. **Intelligence.** Register a high-confidence DOMAIN indicator with a future expiry using a reserved example domain. Submit a matching synthetic event. Inspect the detection and resulting incident. Repeat with an expired indicator and check that no new incident is attributed to that match. No network probe is needed.
5. **Approval.** In a project shared by both accounts propose a rollback simulation. Check that the proposer cannot approve it. Have the second user review and authorize it. Disable responses and confirm execution is blocked. Re-enable and execute. Verify the single stored effect in the audit history. No deployed model changes.

For a reproducible check without keeping demonstration data, run scripts/verify-enterprise.ps1 against the local dependencies. This exercises HTTP requests and workers in a disposable database. It does not automate browser clicks.
