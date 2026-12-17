# Working in this repository

Product context starts at `docs/README.md`; how to run and operate things is in `README.md` and `docs/engineering/`. UI work follows `design-system/CLAUDE.md`.

## Exams

Each exam has its own folder, `exams/<code>/` (see `exams/README.md`): format, scoring, content map, gaps, and the content only that exam uses. Exams are independent: one exam's code or content never imports or refers to another's. Shared content stays in `content/`.

## Architecture

Each area has its own definition. Read the file for the area you are changing; it overrides habits from other projects.

| Area | Pattern | Read |
| --- | --- | --- |
| Android, iOS and web client (`composeApp/`) | MVI on the multiplatform `ViewModel` (MVVM only under the conditions in that file) | `composeApp/CLAUDE.md` |
| Backend (`server/`) | Layered: routes → services → ports → adapters, package by feature, plus the security rules | `server/CLAUDE.md` |
| Shared module (`shared/`) | Pure Kotlin: API contract, validation, scoring | `shared/CLAUDE.md` |
| UI look and copy | Tokens and components from the design handoff | `design-system/CLAUDE.md` |

Dependencies point one way: `composeApp` and `server` depend on `shared`; they never depend on each other. Open deviations from these definitions are listed at the end of each file; do not copy them into new code.

## Rules

1. **Remove unused imports.** Whenever you create or edit a Kotlin file, look for imports that nothing uses and delete them before you finish, including ones left behind by code you removed.
2. **Run lint before creating a pull request.** Run `./gradlew :androidApp:lint` (it is the only lint configured; there is no ktlint or detekt) and fix what it reports in the code you changed. If you add a lint tool later, update this line. A hook (`.claude/settings.json`, `.claude/hooks/lint-before-pr.sh`) runs it automatically before `gh pr create` and blocks the PR if it fails. Say in the PR description if lint could not run or reported something you chose not to fix.
3. **Follow the architecture file of the area you change** (table above). If the change cannot follow it, say why in the PR description.
4. **Backend changes: go through the security checklist** in `server/CLAUDE.md` and keep `docs/engineering/security-review.md` current when you add a public route, a table, an upload or a dependency on a new service.
5. **Planning a feature: go through `docs/engineering/new-feature-checklist.md`** before designing it and before calling it done. It includes the parts that are easy to forget: an admin screen to manage the content (list, create, edit, status, delete), content to start with, the proxy and CORS limits, readable web addresses, and what the owner must do after a merge.
6. **Never commit on `main`.** Every change goes on its own new branch made from the latest `origin/main` (`git fetch origin && git switch -c <name> origin/main`), and reaches `main` only through a pull request. Check `git branch --show-current` before every commit; if it says `main`, stop and move the work to a new branch first. Never push to `main`, and never reuse a branch whose pull request is already merged.
7. **Never commit or open a pull request on your own.** Leave changes uncommitted and ask first ("Want me to commit this?" / "Want me to open a PR?"). Approval for one commit or PR does not carry over to the next. Rule 2 (lint) still applies once a PR is approved.
