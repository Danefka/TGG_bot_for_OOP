create index tasks_by_slot on tasks (slot);
create index student_task_history on training_sessions (student_id, task_id, id);
