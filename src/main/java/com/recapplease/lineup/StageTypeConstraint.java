package com.recapplease.lineup;

import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Hibernate wrote a check constraint listing the place types when the stage table was created, and ddl-auto=update
 * never changes it: a database from before ACTIVITY (M1) refuses every activation. The type is an enum in Java and
 * PlaceRequest is validated, so the constraint goes; a new type later won't hit the same wall.
 */
@Component
class StageTypeConstraint implements SmartInitializingSingleton {

    private final JdbcTemplate jdbc;

    StageTypeConstraint(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void afterSingletonsInstantiated() {
        // PostgreSQL and H2 both know this statement; nothing happens where the constraint isn't there
        jdbc.execute("alter table stage drop constraint if exists stage_type_check");
    }
}
