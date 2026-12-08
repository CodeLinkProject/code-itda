-- Expected: no unmapped DB concept codes, and 90 questions across 30 concepts.
SELECT DISTINCT q.concept_code
FROM quiz_question q
LEFT JOIN concepts c ON c.concept_code = q.concept_code
WHERE q.subject_code = 'DB' AND c.concept_code IS NULL
ORDER BY q.concept_code;

SELECT COUNT(*) AS questions, COUNT(DISTINCT concept_code) AS concepts
FROM quiz_question
WHERE subject_code = 'DB';
