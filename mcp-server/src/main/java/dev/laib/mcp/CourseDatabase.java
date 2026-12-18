package dev.laib.mcp;

import liquibase.Contexts;
import liquibase.LabelExpression;
import liquibase.Liquibase;
import liquibase.database.jvm.JdbcConnection;
import liquibase.resource.ClassLoaderResourceAccessor;
import org.postgresql.ds.PGSimpleDataSource;

import javax.sql.DataSource;

public final class CourseDatabase {
    static PGSimpleDataSource fromEnvironment() {
        var db = new PGSimpleDataSource();
        String url = System.getenv("LAIB_DB_URL");
        if (url == null || !url.startsWith("jdbc:postgresql:")) {
            throw new IllegalArgumentException("Set LAIB_DB_URL to a PostgreSQL JDBC URL");
        }
        db.setURL(url);
        db.setUser(System.getenv("LAIB_DB_USER"));
        db.setPassword(System.getenv("LAIB_DB_PASSWORD"));
        db.setReadOnlyMode("always");
        db.setConnectTimeout(5);
        db.setSocketTimeout(10);
        return db;
    }

    /** Run separately with a migration role. The MCP process needs only SELECT. */
    public static void main(String[] args) throws Exception {
        migrate(fromEnvironment());
    }

    static void migrate(DataSource db) throws Exception {
        try (var connection = db.getConnection();
             var resources = new ClassLoaderResourceAccessor();
             var liquibase = new Liquibase("db/course.sql", resources, new JdbcConnection(connection))) {
            liquibase.update(new Contexts(), new LabelExpression());
        }
    }
}
