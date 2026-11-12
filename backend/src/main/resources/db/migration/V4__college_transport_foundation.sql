CREATE EXTENSION IF NOT EXISTS btree_gist;

ALTER TABLE colleges ADD COLUMN timezone VARCHAR(64);
ALTER TABLE student_profiles ADD CONSTRAINT student_profiles_college_id_id_unique UNIQUE (college_id, id);

CREATE TABLE buses (
    id UUID PRIMARY KEY,
    college_id UUID NOT NULL REFERENCES colleges(id),
    code VARCHAR(64) NOT NULL,
    display_name VARCHAR(200) NOT NULL,
    capacity INTEGER NOT NULL CHECK (capacity > 0),
    status VARCHAR(16) NOT NULL CHECK (status IN ('ACTIVE', 'INACTIVE', 'MAINTENANCE')),
    capacity_guard BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (college_id, id), UNIQUE (college_id, code)
);
CREATE TABLE routes (
    id UUID PRIMARY KEY,
    college_id UUID NOT NULL REFERENCES colleges(id),
    code VARCHAR(64) NOT NULL,
    name VARCHAR(200) NOT NULL,
    status VARCHAR(16) NOT NULL CHECK (status IN ('ACTIVE', 'INACTIVE')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (college_id, id), UNIQUE (college_id, code)
);
CREATE TABLE stops (
    id UUID PRIMARY KEY,
    college_id UUID NOT NULL REFERENCES colleges(id),
    code VARCHAR(64) NOT NULL,
    name VARCHAR(200) NOT NULL,
    status VARCHAR(16) NOT NULL CHECK (status IN ('ACTIVE', 'INACTIVE')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (college_id, id), UNIQUE (college_id, code)
);
CREATE TABLE route_stops (
    id UUID PRIMARY KEY,
    college_id UUID NOT NULL,
    route_id UUID NOT NULL,
    stop_id UUID NOT NULL,
    stop_order INTEGER NOT NULL CHECK (stop_order > 0),
    UNIQUE (college_id, route_id, id),
    UNIQUE (college_id, route_id, stop_order),
    UNIQUE (college_id, route_id, stop_id),
    FOREIGN KEY (college_id, route_id) REFERENCES routes (college_id, id),
    FOREIGN KEY (college_id, stop_id) REFERENCES stops (college_id, id)
);
CREATE TABLE student_bus_assignments (
    id UUID PRIMARY KEY,
    college_id UUID NOT NULL,
    student_profile_id UUID NOT NULL,
    bus_id UUID NOT NULL,
    route_id UUID NOT NULL,
    boarding_route_stop_id UUID NOT NULL,
    alighting_route_stop_id UUID NOT NULL,
    direction VARCHAR(16) NOT NULL CHECK (direction IN ('INBOUND', 'OUTBOUND')),
    valid_from DATE NOT NULL CHECK (isfinite(valid_from)),
    valid_through DATE CHECK (valid_through IS NULL OR (isfinite(valid_through) AND valid_through >= valid_from)),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CHECK (boarding_route_stop_id <> alighting_route_stop_id),
    FOREIGN KEY (college_id, student_profile_id) REFERENCES student_profiles (college_id, id),
    FOREIGN KEY (college_id, bus_id) REFERENCES buses (college_id, id),
    FOREIGN KEY (college_id, route_id) REFERENCES routes (college_id, id),
    FOREIGN KEY (college_id, route_id, boarding_route_stop_id) REFERENCES route_stops (college_id, route_id, id),
    FOREIGN KEY (college_id, route_id, alighting_route_stop_id) REFERENCES route_stops (college_id, route_id, id),
    EXCLUDE USING gist (student_profile_id WITH =, direction WITH =, daterange(valid_from, valid_through, '[]') WITH &&)
);
CREATE INDEX assignments_student_lookup ON student_bus_assignments (college_id, student_profile_id, direction, valid_from);
CREATE INDEX assignments_bus_lookup ON student_bus_assignments (college_id, bus_id, direction, valid_from);
