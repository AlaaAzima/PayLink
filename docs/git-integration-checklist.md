# Git & Final Integration Checklist

Use this checklist before tagging the final Phase 2 submission (`final`) on `main`. Do **not** execute merges or tag creation without explicit team/reviewer sign-off.

## 1. Feature Branch Review
- [x] Work isolated on dedicated feature branch `feat/phase2-remaining-deliverables` (original `final-updates` and `main` branches preserved).
- [ ] Verify `git status` shows no unintended artifacts, credentials, or local IDE files.
- [ ] Verify **Prompt Log** (`docs/Prompts/prompt-log.md`) is updated manually by the team with Phase 2 entries and rejected AI suggestions.
- [ ] Verify **Demo Video** (8 minutes: pay bill via mock biller, failed payment refund, pipeline deployment) is recorded manually by the team.

## 2. Pull Request & Code Review (`feat/phase2-remaining-deliverables` → `final-updates` / `main`)
- [ ] Commit changes cleanly in logical groups (e.g., RabbitMQ + Actuator, CI/CD & Docker, k6 & Performance docs, ADRs/Design Patterns/Final Report).
- [ ] Push `feat/phase2-remaining-deliverables` to `origin`.
- [ ] Open Pull Request targeting `main` (preserving `test:` → `feat:` TDD commit history in `git log`, including `f54a4fb`, `938135f`, `32a830a`, `b46b689`, `13eb360`, `11b2fd4`).
- [ ] Confirm another teammate reviews and approves the PR per Student Brief §5 & §7.
- [ ] Confirm GitHub Actions `PayLink CI Pipeline` passes (Checkstyle, full Maven test suite, `jacoco:check >= 70%`, `docker compose config --quiet`, backend & mock-biller image builds).

## 3. Merge & Final Verification on `main`
- [ ] Merge PR using **Merge Commit** (`git merge --no-ff`) or non-destructive merge so TDD commit history remains intact (avoid squashing away red-green-refactor commits).
- [ ] Pull updated `main` locally and run:
  ```bash
  ./mvnw clean test checkstyle:check jacoco:check
  ```
- [ ] Boot full Docker Compose stack locally and confirm all 6 services (`db`, `rabbitmq`, `electroco-mock`, `aquaco-mock`, `topupnet-mock`, `app`) run:
  ```bash
  docker compose up --build -d
  curl -sf http://localhost:8080/actuator/health
  ```
- [ ] Run NFR-2 k6 load test (`k6 run performance/k6/paylink-nfr2-load-test.js`) and update `docs/performance-nfr2-results.md` + `docs/final-report.md` with live measurements.
- [ ] Export `docs/final-report.md` to PDF (≤ 15 pages) for course portal submission.

## 4. Final Tag (`final`)
- [ ] After explicit approval on `main`, create and push the graded release tag:
  ```bash
  git checkout main
  git pull origin main
  git tag -a final -m "PayLink Phase 2 Final Submission"
  git push origin final
  ```
