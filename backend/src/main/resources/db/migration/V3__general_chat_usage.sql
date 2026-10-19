ALTER TABLE llm_usage DROP CONSTRAINT IF EXISTS llm_usage_task_check;
ALTER TABLE llm_usage ADD CONSTRAINT llm_usage_task_check
    CHECK (task IN ('ROADMAP', 'GUIDE_STEP', 'GENERAL_CHAT', 'EXTRACTION', 'EMBEDDING'));
