# 08 — Non-functional requirements

The targets below are initial proposals. Adjust them after the first tests with real users.

| ID | Category | Requirement | Initial target |
| --- | --- | --- | --- |
| NFR-01 | Performance | Exercises load fast | Item screen ready in under 2 s on 4G; audio starts in under 1 s after tap |
| NFR-02 | Performance | AI results are fast | Writing feedback in under 15 s; speaking feedback in under 10 s after recording ends (p90) |
| NFR-03 | Scalability | Support many users at once, including peaks before exam dates | Stateless API; queue-based AI processing; autoscaling |
| NFR-04 | Accessibility | Works with screen readers | WCAG 2.2 AA; transcripts for all audio; adjustable font size; dark mode; optional extra time in practice mode |
| NFR-05 | Internationalization | Ready for more languages later | All strings external from day one; English is the only UI and content language at launch |
| NFR-06 | Security | Protect personal data and voice recordings | TLS, encryption at rest, signed URLs, least-privilege access, regular dependency scanning |
| NFR-07 | Privacy | Users control storage and deletion of their data | Explicit consent before recording; delete recordings or the account from settings; data used to train models only with opt-in; LGPD and GDPR compliance; guardian consent for users under 18 (if minors are allowed) |
| NFR-08 | Offline | Downloaded exercises are available offline where possible | Objective items and their audio work offline; attempts sync later; speaking and writing feedback need a connection |
| NFR-09 | Reliability | Interrupted sessions can be recovered | Attempts and mock tests autosave; resume after app close, call or connection loss |
| NFR-10 | Availability | The service is up | 99.5% monthly uptime for the API at launch |
| NFR-11 | Maintainability | Modular and extensible architecture | New engine type = new renderer + scorer; new task type or exam = configuration + content |
| NFR-12 | Observability | Monitor errors and metrics | Error tracking, latency dashboards, AI cost and failure-rate dashboards, alerts |
| NFR-13 | Audio quality | Recordings are good enough to score | Microphone check before speaking tasks; noise detection with a warning; minimum sample rate defined by the STT/assessment vendor |
| NFR-14 | AI cost | AI spend is controlled | Cost tracked per request and per user; plan limits enforced; budget alerts |
| NFR-15 | Scoring reliability | Score estimates can be trusted | Exam-scale estimates shown as ranges and only after calibration against human-rated and official results |
| NFR-16 | Legal / IP | No trademark or copyright misuse | Exam names used only descriptively, with a non-affiliation notice; only original or licensed content |
| NFR-17 | Analytics | Product decisions are based on data | Event tracking for funnels (sign-up → diagnostic → first exercise → subscription) and retention |
| NFR-18 | PDF reports | Progress PDFs are fast, accessible and safe to share | Generated in under 10 s; tagged (accessible) PDF; never includes recordings or email address; name and target exam included only if the user chooses; every page carries the "estimated, not official" notice |
