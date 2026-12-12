# MariaDB initialization scripts

Place numbered `.sql`, `.sql.gz`, or executable `.sh` initialization scripts in this directory. MariaDB runs them when it creates a fresh `mariadb_data` volume.

These are one-time database bootstrap scripts. Later schema changes should use versioned application migrations (for example, Flyway) so they are applied to an existing database as well. The backend has JDBC connectivity but does not yet contain repository code or an agreed notes schema, so no tables are created by this initial Docker setup.

To intentionally rerun the bootstrap scripts in a local development environment, stop the stack and remove its database volume with `docker compose down --volumes`; this permanently deletes the local database contents.
