ALTER TABLE faculty_profiles
    ADD COLUMN email VARCHAR(254),
    ADD COLUMN designation VARCHAR(120);

CREATE UNIQUE INDEX uq_faculty_profiles_email
    ON faculty_profiles (LOWER(email))
    WHERE email IS NOT NULL;
