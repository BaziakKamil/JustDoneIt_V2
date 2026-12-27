---
name: justdoneit-review
description: >-
  Runs independent multi-agent code reviews for JustDoneIt v2 in two modes:
  (1) Task Review — 2 independent senior reviewers after each task (BE-XX, KMP-XX, AND-XX, IOS-XX, WEB-XX)
  focusing on Security/Edge Cases and SOLID/DRY/Clean Code/Tests;
  (2) Sprint Audit — 3 independent principal/senior reviewers at the end of each sprint
  focusing on AppSec/Pentest (OWASP), Modularization/Package DAG, and API Contract/KMP Readiness.
---

# JustDoneIt Review & Audit Workflow

Use this skill after finishing a task (Mode 1: **Task Review**) or at the end of a sprint (Mode 2: **Sprint Audit**).
All subagents MUST be launched in parallel with `invoke_subagent` (`TypeName: "research"`) so they have **zero prior conversation context** and review the code cold.

Always respect `AGENTS.md` (especially: never implement "Poza zakresem MVP" items, ask before adding new dependencies or changing API contracts/entity names, keep `AGENTS_LOG.md` append-only).

## Pre-Implementation Checklist (Before Writing Code for Any Task)
Before starting any task (`BE-XX`, `KMP-XX`, `AND-XX`, `IOS-XX`, `WEB-XX`):
1. Ensure you are on a fresh feature branch created from `main` named `<task-id>_<short_snake_case_description>` (e.g., `be-05_projects_crud_and_visibility`), NEVER directly on `main`.
2. In Task Review, verify `git branch --show-current` matches the task branch naming convention targeting `main`.

---

## Mode 1: Task Review (after each `BE-XX` / `KMP-XX` / `AND-XX` / `IOS-XX` / `WEB-XX`)

1. **Launch 2 independent senior reviewers in parallel** (`TypeName: "research"`):
   - **Role 1 — `Senior Security & Edge-Case Reviewer`:**
     - Inspects `git status`, `git diff`, all new/modified files, `AGENTS.md`, and the task's section in `just_done_it_plan_architektura.md`.
     - Checks: auth/RBAC permission matrix, race conditions / TOCTOU / transaction boundaries, `CLOSED` immutability invariant (from Sprint 2 onward), input validation / injection / encoding, error handling (`ProblemDetail` without leaks), and task acceptance criteria.
     - Categorizes findings strictly as `MUST` / `SHOULD` / `COULD` with exact `file:line`, reason, and concrete fix.
   - **Role 2 — `Senior Architecture & Clean Code Reviewer`:**
     - Inspects the same diff and touched files plus surrounding package imports.
     - Checks: SOLID (SRP, DIP), DRY, Clean Code (naming, no dead code, no `!!`, no overengineering), Kotlin / Spring Boot 4 / KMP idioms, package boundaries (no new cycles; controllers never call repositories directly), and test coverage/isolation/determinism.
     - Categorizes findings strictly as `MUST` / `SHOULD` / `COULD` with exact `file:line`, reason, and concrete fix.

2. **Triage & Fix:**
   - Deduplicate findings from both reviewers (note overlapping findings — they are highest signal).
   - Fix all **`MUST`** and **`SHOULD`** findings within task scope (ask the user first if a fix requires a new dependency or breaking API/schema change).
   - List **`COULD`** findings concisely for the user to decide together.

3. **Verify & Log:**
   - Run the full relevant test suite (`./gradlew check` in `backend/`, and for KMP tasks run from `clients/`: `./gradlew :shared:compileCommonMainKotlinMetadata :shared:testAndroidHostTest` plus relevant target tests like `:shared:iosSimulatorArm64Test` / `:shared:wasmJsTest`).
   - Append a brief entry to `AGENTS_LOG.md`.

---

## Mode 2: Sprint Audit (at the end of each sprint: e.g. after `BE-04`, `BE-07`, `BE-10`, `KMP-03`, `AND-03`, `IOS-03`, `WEB-03`)

1. **Launch 3 independent principal/senior reviewers in parallel** (`TypeName: "research"`):
   - **Role 1 — `AppSec & Pentest Reviewer`:**
     - Offensive OWASP API Security Top 10 audit across the entire repository (auth, JWT/sessions, rate limiting, BOLA/BFLA, injection, file uploads/magic bytes, CORS, HTTP security headers, Docker/CI/secrets/PII in logs).
     - Categorizes findings as `CRITICAL/HIGH (MUST)` / `MEDIUM (SHOULD)` / `LOW/HARDENING (COULD)` with attack scenario and concrete fix.
   - **Role 2 — `Modularization & DAG Architect`:**
     - Audits package/module dependency graph across the codebase (`config -> auth -> user -> shared`, plus `project`, `materialrequest`, `attachment`, `comment`, `notification`, and KMP `clients/shared/` vs platform apps).
     - Flags cyclic dependencies, misplaced classes, fat packages, and premature overengineering.
     - Recommends concrete, low-friction structural improvements.
   - **Role 3 — `API Contract & KMP-Readiness Reviewer`:**
     - Audits REST endpoints, DTOs, `ProblemDetail` (`code`, `fieldErrors`), OpenAPI `/v3/api-docs`, pagination, and auth/session flows for compatibility with KMP clients (`Ktor` + `kotlinx.serialization` on Android, iOS, and Web `wasmJs`).
     - Categorizes findings as `MUST` / `SHOULD` / `COULD`.

2. **Triage, Fix & Verify:**
   - Merge all 3 reports, fix all `MUST` and `SHOULD` items (asking before adding dependencies or altering committed migrations / API contracts), and present `COULD` items.
   - Verify zero package cycles and run a clean build (`./gradlew clean check`).
   - Append findings and architectural decisions to `AGENTS_LOG.md`.
