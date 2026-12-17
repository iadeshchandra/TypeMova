# TypeMova Phase 2 slice 1 — phonetic engine core (staged, not pushed)

- `packs/kothon.json`, `packs/hindi.json` — language rule-packs (data).
- `engine/` — pure-Kotlin engine + generated pack objects. No Android deps.
- `tests/PhoneticEngineTest.kt` — JUnit acceptance tests for CI.
- `tests/run_tests.py` + `tests/engine_mirror.py` — identical-algorithm
  Python mirror so the suite executes without a JDK; keep in lock-step.
- `tools/generate_packs.py` — JSON → Kotlin pack objects.
- `PACK-FORMAT.md`, `testwords.md`, `SLICE2-PLAN.md` — schema, published
  test list, integration plan.

Run tests: `python3 tests/run_tests.py` (expect PASS 148 FAIL 0).
Regenerate packs after JSON edits: `python3 tools/generate_packs.py`.
