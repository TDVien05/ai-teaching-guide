-- Registration only asks for a username and password; students choose their grade right after signing in.
-- A student may therefore have no grade for a short time (UserResponse.profileComplete = false).
ALTER TABLE users DROP CONSTRAINT ck_users_student_grade;
