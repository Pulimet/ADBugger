# Agent rules

- **Deploy**: when the maintainer says "Deploy", merge the current changes into the remote default branch (`master`) and push it. This repository has no `main` branch.
- **Remote branches**: never push any branch other than `master` to the remote. Keep feature branches local; only `master` is published.
- **UI**: use the theme tokens in `src/main/kotlin/ui/theme/` (`MyColors`, `Dimensions`, `Motion`) and existing widgets; do not hardcode colors. Screenshots in `docs/screenshots/` must use placeholder data (for example `com.example.app`), never real package names or environment variables.
