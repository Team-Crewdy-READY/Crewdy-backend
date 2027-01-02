-- Part 5의 유형과 임시 묶음 (기획안 5-3, D-058). 없으면 문제 파일의 모든 줄이 "없는 유형"이 된다 (docs#172)
-- 가짜 데이터를 먼저 넣은 개발 DB에서도 돌도록, 이미 있으면 그대로 둔다
INSERT INTO type_group (code, name, sort_order) VALUES
  ('TG01', '품사·문장 구조', 1),
  ('TG02', '동사·준동사', 2),
  ('TG03', '전치사·접속사', 3),
  ('TG04', '어휘·표현', 4)
ON DUPLICATE KEY UPDATE code = type_group.code;

INSERT INTO question_type (part, name, type_group_id, sort_order)
SELECT 5, t.name, g.id, t.sort_order
FROM (VALUES
  ROW('품사', 'TG01', 1),
  ROW('문장 구조', 'TG01', 2),
  ROW('시제', 'TG02', 3),
  ROW('준동사', 'TG02', 4),
  ROW('전치사', 'TG03', 5),
  ROW('접속사', 'TG03', 6),
  ROW('문맥 어휘', 'TG04', 7),
  ROW('관용 표현', 'TG04', 8)
) AS t (name, group_code, sort_order)
JOIN type_group g ON g.code = t.group_code
ON DUPLICATE KEY UPDATE name = question_type.name;
