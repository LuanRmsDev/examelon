# Requests and incidents: runbooks

## A person asks for their rights

Channel: `privacy@examelon.app` (forwards to the owner). Deadlines: GDPR and UK GDPR one month (extendable by two for complex requests); LGPD simple confirmation at once and a full answer within 15 days; CCPA 45 days. **Aim for 7 days.** Keep a note of date received, what was asked, the decision and the date answered (a spreadsheet is enough; no more personal data than needed).

1. **Verify identity.** Reply asking them to write from the account's email, or to confirm something only the account holder knows (sign-up month, target exam). Never act on a request that comes from another address without more proof. Do not collect an ID document unless truly needed.
2. **Find the account.** Admin dashboard > Users > search by email.
3. **Do the request:**

| Request | How |
| --- | --- |
| Access or copy | Export the rows for the user id from the tables in [data-inventory.md](data-inventory.md) (profile, results, snapshots, reviews, plan, counters) plus the auth email and timestamps. Send as JSON or CSV by email to the account address. No admin tool exports it yet; a read-only SQL query per table is acceptable until one is built |
| Correction | The learner can edit the profile in the app. For a wrong email or other facts, change it for them or ask them to |
| Deletion | The learner uses Profile > Delete account. For someone who cannot sign in, use Users > the learner > **Delete** (types the learner's email; refused while a store or card subscription is active, so ask them to cancel first). It runs the same deletes as `delete_own_account` and is written to the audit log (`user.delete`) |
| Restriction or objection | Suspend the account (Users > Suspend) while you assess |
| Withdraw consent for the optional name or country | Remove them from the profile |
| Stop ads | Premium removes ads; consent is changed in the app's privacy choices |
| Complaint about a score | Review the test result; explain it; scores are estimates |

4. **Answer** with what you did and the date; mention the right to complain to the regulator (ANPD in Brazil).
5. Refusals (manifestly unfounded or excessive requests, legal duty to keep a tax record) must say why.

## Child under the minimum age

If someone tells you a child below the minimum age has an account: delete it as above within 48 hours, reply to the reporter, and note it. The app already refuses a birth year below the minimum.

## Security incident or data breach

A *personal data breach* is any accidental or unlawful destruction, loss, change, disclosure of or access to personal data (a leaked database dump, a stolen administrator session, a misconfigured bucket, the webhook secret leaking and being used).

**Clock:** GDPR 72 hours to the authority from when you become aware, if it is likely to risk people; LGPD, report to the ANPD and the affected people within **3 business days** of knowing, for relevant risk (**verify the current resolution**); tell affected people directly without delay when the risk is high (GDPR Art. 34).

1. **Contain (first hour).** Revoke the leaked credential: rotate the Supabase database password and keys, the `REVENUECAT_WEBHOOK_SECRET`, R2 keys, the import token; end admin sessions (restart the API clears the in-memory ones); close a public bucket path; take the VM off the network if it is compromised.
2. **Preserve evidence.** Copy the logs and the audit log before they rotate. Note times in UTC.
3. **Assess.** What data (emails, profiles, test reviews), how many people, in which countries, how likely to harm them (emails and names: low to medium; test reviews and transcripts: medium). Was it encrypted? Check the Supabase and Cloudflare logs.
4. **Notify**, if required: the ANPD through its online incident form; each EU authority where affected people live, or the lead authority if you have a representative; the UK ICO; US states with breach-notification laws (every state has one; most trigger on name plus a sensitive identifier, which this data mostly is not, but check); affected people by email in plain words: what happened, what data, what you did, what they should do, and who to contact. Brazilian law also asks you to name the *encarregado*.
5. **Fix and learn.** Patch the cause, add a test, update `security-review.md`, and write a short post-mortem in this folder or the operations doc. Keep the record of every incident, even those you did not have to report.
6. **Tell the processors** involved (Supabase, Oracle) and ask for their logs.

## Law-enforcement or court requests

Do not hand data over on an informal email. Ask for the written order, send it to a lawyer, and give only what it requires. Under Marco Civil, a Brazilian court can order access logs. Record the request.

## Takedown or copyright notice

Handled through `support@examelon.app` as described on [/legal/copyright](../../composeApp/src/wasmJsMain/resources/legal/copyright.html): check, remove if valid, reply, keep a note.

## Yearly review (put it in the calendar)

Re-read the privacy page against the code; re-check the store forms; check processors' region and terms; delete old logs and support mail by the stated schedule; test an account deletion end to end; update `laws.md` for anything that changed.
