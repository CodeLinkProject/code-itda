-- Run ONLY in the scratch database created by scripts/verify-content.ps1.
-- A failing CHECK stops the mysql client with a nonzero exit status.
CREATE TABLE verification_results (
  label VARCHAR(100) PRIMARY KEY, actual_value BIGINT NOT NULL, expected_value BIGINT NOT NULL,
  CHECK (actual_value = expected_value)
);
INSERT INTO verification_results VALUES ('scratch_database_guard', DATABASE() REGEXP '^code_itda_verify_[a-f0-9]{32}$', 1);

CREATE TABLE departments(department_id BIGINT PRIMARY KEY, name VARCHAR(100) NOT NULL);
INSERT INTO departments VALUES (10,'SQL'),(20,'Modeling');
CREATE TABLE students(
  student_id BIGINT PRIMARY KEY, name VARCHAR(50) NOT NULL, email VARCHAR(100),
  department_id BIGINT, score DECIMAL(5,2),
  FOREIGN KEY(department_id) REFERENCES departments(department_id), CHECK(score BETWEEN 0 AND 100)
);
INSERT INTO students VALUES (1,'Ana',NULL,10,90),(2,'Bob','bob@example.invalid',10,90),
  (3,'Kim','',20,80),(4,'노드',NULL,NULL,NULL),(5,'Zed','zed@example.invalid',20,70);
CREATE TABLE courses(course_id BIGINT PRIMARY KEY,title VARCHAR(100));
INSERT INTO courses VALUES (1,'SQL'),(2,'Modeling');
CREATE TABLE enrollments(student_id BIGINT NOT NULL,course_id BIGINT NOT NULL,
  PRIMARY KEY(student_id,course_id), FOREIGN KEY(student_id) REFERENCES students(student_id),
  FOREIGN KEY(course_id) REFERENCES courses(course_id));
INSERT INTO enrollments VALUES (1,1),(1,2),(2,1);
CREATE TABLE products(product_id BIGINT AUTO_INCREMENT PRIMARY KEY,product_code VARCHAR(50) NOT NULL UNIQUE,name VARCHAR(100) NOT NULL);
INSERT INTO products(product_code,name) VALUES('P1','one'),('P2','two');
CREATE TABLE accounts(account_id BIGINT PRIMARY KEY,balance INT NOT NULL);
INSERT INTO accounts VALUES(1,300),(2,100);
CREATE TABLE employees(employee_id BIGINT PRIMARY KEY,manager_id BIGINT);
INSERT INTO employees VALUES(1,NULL),(2,1),(3,2),(4,4);

INSERT INTO verification_results SELECT 'entity_primary_key',COUNT(*),1 FROM information_schema.table_constraints WHERE table_schema=DATABASE() AND table_name='students' AND constraint_type='PRIMARY KEY';
INSERT INTO verification_results SELECT 'attribute_check',COUNT(*),1 FROM information_schema.table_constraints WHERE table_schema=DATABASE() AND table_name='students' AND constraint_type='CHECK';
INSERT INTO verification_results SELECT 'relationship_foreign_keys',COUNT(*),2 FROM information_schema.table_constraints WHERE table_schema=DATABASE() AND table_name='enrollments' AND constraint_type='FOREIGN KEY';
INSERT INTO verification_results SELECT 'composite_identifier_columns',COUNT(*),2 FROM information_schema.key_column_usage WHERE table_schema=DATABASE() AND table_name='enrollments' AND constraint_name='PRIMARY';
INSERT INTO verification_results SELECT 'normalized_department_join',COUNT(*),4 FROM students s JOIN departments d ON d.department_id=s.department_id;
INSERT INTO verification_results SELECT 'one_to_many_join_rows',COUNT(*),3 FROM students s JOIN enrollments e ON e.student_id=s.student_id;
INSERT INTO verification_results SELECT 'null_count_column',COUNT(email),3 FROM students;
INSERT INTO verification_results SELECT 'null_count_rows',COUNT(*),5 FROM students;
INSERT INTO verification_results SELECT 'null_empty_string_distinct',COUNT(*),1 FROM students WHERE email='';
INSERT INTO verification_results SELECT 'surrogate_and_business_keys',COUNT(DISTINCT product_code),2 FROM products;
INSERT INTO verification_results SELECT 'distinct_departments',COUNT(*),3 FROM (SELECT DISTINCT department_id FROM students) d;
INSERT INTO verification_results SELECT 'select_where',COUNT(*),3 FROM students WHERE score>=80;
INSERT INTO verification_results VALUES('character_vs_byte_length',CHAR_LENGTH('노드') < LENGTH('노드'),1);
INSERT INTO verification_results VALUES('null_not_in_unknown',(2 NOT IN(1,NULL)) IS NULL,1);
INSERT INTO verification_results SELECT 'where_between_inclusive',COUNT(*),3 FROM students WHERE (department_id=10 OR department_id=20) AND score BETWEEN 80 AND 100;
INSERT INTO verification_results SELECT 'group_having',COUNT(*),1 FROM (SELECT department_id FROM students WHERE score IS NOT NULL GROUP BY department_id HAVING AVG(score)>=80) grouped;
INSERT INTO verification_results SELECT 'stable_top_order',student_id,1 FROM students ORDER BY score DESC,student_id LIMIT 1;
INSERT INTO verification_results SELECT 'left_join_preserves_missing',COUNT(*),5 FROM students s LEFT JOIN departments d ON d.department_id=s.department_id;
INSERT INTO verification_results SELECT 'standard_using_join',COUNT(*),4 FROM students s INNER JOIN departments d USING(department_id);
INSERT INTO verification_results VALUES('scalar_no_rows_is_null',(SELECT score FROM students WHERE student_id=999) IS NULL,1);
INSERT INTO verification_results SELECT 'scalar_aggregate_subquery',COUNT(*),2 FROM students WHERE score>(SELECT AVG(score) FROM students);
INSERT INTO verification_results SELECT 'union_removes_duplicate',COUNT(*),3 FROM (SELECT department_id FROM students WHERE score>=80 UNION SELECT department_id FROM students) u;
INSERT INTO verification_results SELECT 'intersect_supported',COUNT(*),1 FROM (SELECT department_id FROM students WHERE department_id=10 INTERSECT SELECT department_id FROM students) i;
INSERT INTO verification_results SELECT 'except_supported',COUNT(*),1 FROM (SELECT department_id FROM students WHERE department_id IS NOT NULL EXCEPT SELECT department_id FROM students WHERE department_id=10) e;
INSERT INTO verification_results SELECT 'rollup_grouping_total',COUNT(*),1 FROM (SELECT department_id,GROUPING(department_id) is_total FROM students GROUP BY department_id WITH ROLLUP) r WHERE is_total=1;
INSERT INTO verification_results SELECT 'rank_ties_and_gaps',r,3 FROM (SELECT student_id,RANK() OVER(ORDER BY score DESC) r FROM students WHERE score IS NOT NULL) r WHERE student_id=3;
INSERT INTO verification_results SELECT 'dense_rank_ties',r,2 FROM (SELECT student_id,DENSE_RANK() OVER(ORDER BY score DESC) r FROM students WHERE score IS NOT NULL) r WHERE student_id=3;
INSERT INTO verification_results SELECT 'explicit_rows_running_sum',total,180 FROM (SELECT student_id,SUM(score) OVER(PARTITION BY department_id ORDER BY student_id ROWS BETWEEN UNBOUNDED PRECEDING AND CURRENT ROW) total FROM students) r WHERE student_id=2;
INSERT INTO verification_results SELECT 'top_n_rows',COUNT(*),3 FROM (SELECT student_id FROM students ORDER BY score DESC,student_id LIMIT 3) top_n;
INSERT INTO verification_results SELECT 'recursive_cte_depth',MAX(depth),2 FROM (WITH RECURSIVE org AS (SELECT employee_id,manager_id,0 depth FROM employees WHERE manager_id IS NULL UNION ALL SELECT e.employee_id,e.manager_id,o.depth+1 FROM employees e JOIN org o ON e.manager_id=o.employee_id WHERE o.depth<20) SELECT depth FROM org) hierarchy;
INSERT INTO verification_results SELECT 'conditional_pivot',SUM(CASE WHEN department_id=10 THEN score ELSE 0 END),180 FROM students;
INSERT INTO verification_results SELECT 'regex_ascii_names',COUNT(*),4 FROM students WHERE REGEXP_LIKE(name,'^[A-Za-z]+$','c');

START TRANSACTION;
UPDATE accounts SET balance=balance-100 WHERE account_id=1;
UPDATE accounts SET balance=balance+100 WHERE account_id=2;
COMMIT;
INSERT INTO verification_results SELECT 'transaction_conserves_balance',SUM(balance),400 FROM accounts;
START TRANSACTION;
UPDATE students SET score=80 WHERE student_id=1;
SAVEPOINT before_second;
UPDATE students SET score=95 WHERE student_id=2;
ROLLBACK TO SAVEPOINT before_second;
COMMIT;
INSERT INTO verification_results SELECT 'savepoint_keeps_first_change',score,80 FROM students WHERE student_id=1;
INSERT INTO verification_results SELECT 'savepoint_reverts_second_change',score,90 FROM students WHERE student_id=2;
START TRANSACTION;
UPDATE students SET score=100 WHERE student_id=1;
ROLLBACK;
INSERT INTO verification_results SELECT 'rollback_reverts_dml',score,80 FROM students WHERE student_id=1;
ALTER TABLE departments ADD COLUMN location VARCHAR(100);
INSERT INTO verification_results SELECT 'ddl_adds_column',COUNT(*),1 FROM information_schema.columns WHERE table_schema=DATABASE() AND table_name='departments' AND column_name='location';
-- DCL semantics are documentation-only: do not create/grant/revoke users for a content test.
SELECT CONCAT('mysql_content_checks=',COUNT(*),'; all_passed=true') FROM verification_results;
