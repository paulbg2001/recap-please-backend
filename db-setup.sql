-- One-time local setup, run as the postgres superuser:
--   psql -U postgres -h localhost -f db-setup.sql
CREATE USER recap WITH PASSWORD 'recap';
CREATE DATABASE recap OWNER recap;
