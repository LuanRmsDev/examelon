# Working in this repository

Product context starts at `docs/README.md`; how to run and operate things is in `README.md` and `docs/engineering/`. UI work follows `design-system/CLAUDE.md`.

## Rules

1. **Remove unused imports.** Whenever you create or edit a Kotlin file, look for imports that nothing uses and delete them before you finish, including ones left behind by code you removed.
2. **Run lint before creating a pull request.** Run `./gradlew :androidApp:lint` (it is the only lint configured; there is no ktlint or detekt) and fix what it reports in the code you changed. If you add a lint tool later, update this line. Say in the PR description if lint could not run or reported something you chose not to fix.
