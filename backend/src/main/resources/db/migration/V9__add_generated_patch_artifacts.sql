ALTER TABLE execution_jobs
    ADD COLUMN patch_json TEXT,
    ADD COLUMN patch_diff TEXT,
    ADD COLUMN patch_summary TEXT,
    ADD COLUMN base_commit_sha VARCHAR(64),
    ADD COLUMN proposed_branch VARCHAR(200);

