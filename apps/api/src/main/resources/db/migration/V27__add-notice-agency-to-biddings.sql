ALTER TABLE biddings
    ADD COLUMN agency_levels TEXT[],
    ADD COLUMN agency_city VARCHAR(100),
    ADD COLUMN agency_state VARCHAR(2),
    ADD COLUMN uasg VARCHAR(6);
