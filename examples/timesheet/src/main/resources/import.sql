DROP TABLE IF EXISTS timesheet_entries;
DROP FUNCTION IF EXISTS check_daily_hours();
DROP TABLE IF EXISTS projects;
DROP TABLE IF EXISTS users;

CREATE TABLE users
(
    id         SERIAL PRIMARY KEY,
    first_name VARCHAR(30)  NOT NULL,
    last_name  VARCHAR(30)  NOT NULL,
    email      VARCHAR(100) NOT NULL UNIQUE
);
CREATE INDEX users_last_name ON users (last_name);

CREATE TABLE projects
(
    id          SERIAL PRIMARY KEY,
    code        VARCHAR(20) NOT NULL UNIQUE,
    name        VARCHAR(80) NOT NULL,
    description VARCHAR(255)
);

-- one registration per user, project and day
CREATE TABLE timesheet_entries
(
    id          SERIAL PRIMARY KEY,
    user_id     INTEGER       NOT NULL REFERENCES users (id),
    project_id  INTEGER       NOT NULL REFERENCES projects (id),
    work_date   DATE          NOT NULL,
    hours       NUMERIC(4, 2) NOT NULL CHECK (hours >= 0 AND hours <= 8),
    description VARCHAR(255),
    CONSTRAINT timesheet_entries_unique UNIQUE (user_id, project_id, work_date),
    -- whole or half hours only
    CONSTRAINT timesheet_entries_half_hours CHECK (hours * 2 = trunc(hours * 2))
);
CREATE INDEX timesheet_entries_user_date ON timesheet_entries (user_id, work_date);
CREATE INDEX timesheet_entries_project ON timesheet_entries (project_id);

-- the hours of a user on a single day may not add up to more than 8
CREATE FUNCTION check_daily_hours() RETURNS TRIGGER AS
$$
DECLARE
    total NUMERIC;
BEGIN
    -- serialize concurrent registrations of the same user and day, otherwise both could pass the check
    PERFORM pg_advisory_xact_lock(NEW.user_id, NEW.work_date - DATE '1970-01-01');
    SELECT COALESCE(SUM(hours), 0)
    INTO total
    FROM timesheet_entries
    WHERE user_id = NEW.user_id
      AND work_date = NEW.work_date;
    IF total < 0 OR total > 8 THEN
        RAISE EXCEPTION 'Total hours on % would be % for user(id=%), the maximum is 8', NEW.work_date, total, NEW.user_id
            USING ERRCODE = 'check_violation';
    END IF;
    RETURN NULL;
END;
$$ LANGUAGE plpgsql;

CREATE CONSTRAINT TRIGGER timesheet_entries_daily_hours
    AFTER INSERT OR UPDATE
    ON timesheet_entries
    FOR EACH ROW
EXECUTE FUNCTION check_daily_hours();

INSERT INTO users (first_name, last_name, email)
VALUES ('Anna', 'de Vries', 'anna.devries@example.com'),
       ('Bram', 'Jansen', 'bram.jansen@example.com'),
       ('Carla', 'Bakker', 'carla.bakker@example.com');

INSERT INTO projects (code, name, description)
VALUES ('WEB', 'Website redesign', 'New website for the customer'),
       ('API', 'Public API', 'Development of the public REST API'),
       ('VAC', 'Vacation', 'Vacation and leave'),
       ('PUB_VAC', 'Public holiday', 'Public holidays and national days off'),
       ('OPS', 'Platform maintenance', 'Management and maintenance of the platform');

INSERT INTO timesheet_entries (user_id, project_id, work_date, hours, description)
SELECT u.id, p.id, e.work_date, e.hours, e.description
FROM (VALUES ('anna.devries@example.com', 'WEB', DATE '2026-01-05', 6.00, 'Homepage design'),
             ('anna.devries@example.com', 'API', DATE '2026-01-05', 2.00, 'Review endpoints'),
             ('anna.devries@example.com', 'WEB', DATE '2026-01-06', 8.00, 'Homepage implementation'),
             ('bram.jansen@example.com', 'API', DATE '2026-01-05', 7.50, 'Timesheet endpoints'),
             ('bram.jansen@example.com', 'OPS', DATE '2026-01-06', 4.00, 'Database upgrade'),
             ('carla.bakker@example.com', 'OPS', DATE '2026-01-05', 8.00, 'Set up monitoring')) AS e(email, code, work_date, hours, description)
         JOIN users u ON u.email = e.email
         JOIN projects p ON p.code = e.code;
