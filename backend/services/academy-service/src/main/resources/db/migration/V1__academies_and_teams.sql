CREATE TABLE academies (
    id UUID PRIMARY KEY,
    name VARCHAR(120) NOT NULL CHECK (length(trim(name)) > 0),
    city VARCHAR(100) NOT NULL CHECK (length(trim(city)) > 0)
);

CREATE TABLE teams (
    id UUID PRIMARY KEY,
    academy_id UUID NOT NULL REFERENCES academies(id),
    name VARCHAR(100) NOT NULL CHECK (length(trim(name)) > 0),
    category VARCHAR(3) NOT NULL CHECK (category IN ('U9','U10','U11','U12','U13','U14','U15','U16','U17','U18','U19')),
    season VARCHAR(9) NOT NULL CHECK (season ~ '^[0-9]{4}-[0-9]{4}$')
);
CREATE INDEX teams_academy_id_idx ON teams(academy_id);
