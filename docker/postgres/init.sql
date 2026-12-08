-- Runs once on first container start (docker-entrypoint-initdb.d).
-- Creates one database per bounded context; each service owns only its DB.

CREATE DATABASE appointments;
CREATE DATABASE notifications;
CREATE DATABASE billing;
