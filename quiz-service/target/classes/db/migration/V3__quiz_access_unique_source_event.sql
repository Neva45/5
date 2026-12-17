-- Удаляем дубли по source_event_id (оставляем самую раннюю запись на событие)
DELETE FROM quiz_access a
USING quiz_access b
WHERE a.source_event_id IS NOT NULL
  AND a.source_event_id = b.source_event_id
  AND a.id > b.id;

-- Уникальность на уровне БД: одно событие -> одна запись доступа
CREATE UNIQUE INDEX IF NOT EXISTS uk_quiz_access_source_event
    ON quiz_access (source_event_id)
    WHERE source_event_id IS NOT NULL;