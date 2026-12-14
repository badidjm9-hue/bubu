# Visual regression baselines

`qa/visual/baselines/` holds **approved** screenshots. It starts empty on purpose: nothing is invented.

1. Run the workflow. Download the `bubu-qa-screenshots` artifact (flat PNGs named `<flow>_<locale>_<step>.png`).
2. Look at them. For each screen you approve, copy that PNG into `qa/visual/baselines/` with the same name and commit it.
3. From then on `scripts/compare_screenshots.py` compares every run against the baseline with the same name:
   * `match` – at most 1.5 % of pixels differ (`QA_VISUAL_THRESHOLD`, per-channel noise ignored)
   * `CHANGED` – more; the job fails and a diff image is in the `bubu-qa-screenshots` artifact
   * `NEW` – no baseline yet (not a failure, a candidate to approve)
   * `MISSING` – a baseline exists but this run did not produce that screenshot
4. A deliberate design change: replace the affected baselines in the same pull request.

Emulator renders are stable only for the same API level / device profile / language, which is why the names include the locale.
