# Employee login (4.0.1)

Employee IDs of form WIN#### map to lowercase account aliases at staff-login.trendflux.space. Existing work-email login remains supported. Alias domain ownership and approved use must be confirmed before provisioning; do not send recovery mail to unverified aliases. Create users through Supabase Auth Admin with unique private credentials, or use verified work emails. Create organization and matching wf_members rows for the verified Auth user UUID, assigning manager or agent as appropriate. The UI derives no privileges from an employee ID. Do not use phone numbers as passwords or commit personal rosters or credentials. Verify owner and agent sign-in with controlled test accounts, role isolation and reset flow before distributing. No real accounts are provisioned by this change.

## 4.0.3 staging contract

The proposed migration uses the administrator-managed Auth app_metadata boolean wf_must_change_password. A flagged user sees only the password change and sign-out path. The client requires a confirmed password of 12–256 characters. Enforce the company password policy separately in hosted Auth. After a successful password update the app signs out. The database requires a fresh session created after the change. No client can activate an employee, update the flag directly or grant a role.

The hosted project also has an employee onboarding approval gate outside this checkout. Reconcile that service-only workflow before adoption. A valid password and a successful local fixture test are insufficient to verify employee activation. Never bypass the approval gate by setting active membership for a pending employee.
