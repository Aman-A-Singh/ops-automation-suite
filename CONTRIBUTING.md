# Contributing & Git Workflow

This monorepo uses a single-maintainer GitFlow-inspired workflow designed to keep commit history clean, traceable, and CI-verified.

## Branching Model

- `main`: Stable, release-ready state. Updated only via Pull Request from `develop`.
- `develop`: Active integration branch. Updated only via Pull Request from feature/fix branches.
- Feature & fix branches (created from `develop`):
  - `feat/<service-or-feature>`
  - `bugFix/<issue-summary>`
  - `chore/<task-summary>`
  - `docs/<doc-update>`

## Commit Convention

Follow [Conventional Commits](https://www.conventionalcommits.org/) with a service or module scope:

- `feat(generator): add batch session seeding endpoint`
- `fix(generator): preserve lastModifiedTime after stream close`
- `ci: run Maven tests per changed service`
- `docs: document PostgreSQL connection profile`
- `test(generator): add MockMvc integration tests for /stats`

## Pull Request Checklist

1. Branch off `develop` with a descriptive branch name.
2. Ensure `mvn test` passes locally for any modified service.
3. Keep PRs focused on a single service or cross-cutting concern.
4. Ensure GitHub Actions `build-and-test` status check passes before merging.
5. Delete the feature branch after merging.
