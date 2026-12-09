package com.restaurant;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@SpringBootApplication
@EnableScheduling
public class RestaurantApplication {

    public static void main(String[] args) {
        normalizeDatabaseUrl();
        SpringApplication.run(RestaurantApplication.class, args);
    }

    /**
     * Converts standard cloud Postgres URLs (postgres:// or postgresql://user:pass@host:port/db)
     * and standard PGHOST/PGUSER/PGPASSWORD/PGDATABASE env vars from Vercel / Neon / Supabase / Railway
     * into JDBC format before Spring Boot initializes HikariCP.
     */
    private static void normalizeDatabaseUrl() {
        List<String> detectedKeys = new ArrayList<>();
        String prefixedUrl = null;
        String prefixedKey = null;

        for (Map.Entry<String, String> entry : System.getenv().entrySet()) {
            String key = entry.getKey();
            String val = entry.getValue();
            if (key.contains("DB") || key.contains("PG") || key.contains("POSTGRES") || key.contains("DATABASE")) {
                detectedKeys.add(key);
                if (prefixedUrl == null && !isBlank(val)
                        && (key.endsWith("DATABASE_URL") || key.endsWith("POSTGRES_URL"))
                        && !key.equals("DATABASE_URL") && !key.equals("POSTGRES_URL")) {
                    prefixedUrl = val.trim();
                    prefixedKey = key;
                }
            }
        }

        String rawUrl = firstNonBlank(
                System.getenv("DATABASE_URL"),
                System.getenv("POSTGRES_URL"),
                System.getenv("DATABASE_URL_UNPOOLED"),
                System.getenv("POSTGRES_URL_NON_POOLING"),
                System.getenv("POSTGRES_PRISMA_URL"),
                prefixedUrl
        );

        String pgHost = System.getenv("PGHOST");
        String dbHost = System.getenv("DB_HOST");

        if (rawUrl == null && (!isBlank(pgHost) || !isBlank(dbHost))) {
            String host = firstNonBlank(dbHost, pgHost);
            String pgPort = firstNonBlank(System.getenv("DB_PORT"), System.getenv("PGPORT"), "5432");
            String pgDb = firstNonBlank(System.getenv("DB_NAME"), System.getenv("PGDATABASE"), "neondb");
            String jdbcUrl = "jdbc:postgresql://" + host + ":" + pgPort + "/" + pgDb + "?sslmode=require";
            System.setProperty("spring.datasource.url", jdbcUrl);
            if (!isBlank(System.getenv("PGUSER")) && isBlank(System.getenv("DB_USER"))) {
                System.setProperty("spring.datasource.username", System.getenv("PGUSER").trim());
            }
            if (!isBlank(System.getenv("PGPASSWORD")) && isBlank(System.getenv("DB_PASSWORD"))) {
                System.setProperty("spring.datasource.password", System.getenv("PGPASSWORD"));
            }
            System.setProperty("app.db.diagnostic", "Configured via HOST=" + host);
            System.out.println("[Startup] Configured JDBC from host=" + host);
            return;
        }

        if (rawUrl == null) {
            String diag = "DATABASE_URL is NOT set in container environment! Detected DB-related env keys: " + detectedKeys;
            System.setProperty("app.db.diagnostic", diag);
            System.out.println("[Startup] " + diag);
            return;
        }

        // Clean accidental psql prefix or surrounding quotes from Neon copy-paste
        rawUrl = rawUrl.trim();
        if (rawUrl.startsWith("psql ")) {
            rawUrl = rawUrl.substring(5).trim();
        }
        if ((rawUrl.startsWith("'") && rawUrl.endsWith("'")) || (rawUrl.startsWith("\"") && rawUrl.endsWith("\""))) {
            rawUrl = rawUrl.substring(1, rawUrl.length() - 1).trim();
        }
        if (rawUrl.startsWith("jdbc:")) {
            System.setProperty("spring.datasource.url", rawUrl);
            System.setProperty("app.db.diagnostic", "Configured via JDBC URL (" + (prefixedKey != null ? prefixedKey : "DATABASE_URL") + ")");
            return;
        }

        if (rawUrl.startsWith("postgres://") || rawUrl.startsWith("postgresql://")) {
            try {
                URI uri = new URI(rawUrl);
                String host = uri.getHost();
                int dbPort = uri.getPort() > 0 ? uri.getPort() : 5432;
                String path = uri.getPath();
                String query = uri.getRawQuery();

                StringBuilder jdbcUrl = new StringBuilder("jdbc:postgresql://")
                        .append(host).append(":").append(dbPort).append(path);
                if (query != null && !query.isBlank()) {
                    jdbcUrl.append("?").append(query);
                } else {
                    jdbcUrl.append("?sslmode=require");
                }
                System.setProperty("spring.datasource.url", jdbcUrl.toString());

                String userInfo = uri.getUserInfo();
                if (userInfo != null && userInfo.contains(":")) {
                    String[] parts = userInfo.split(":", 2);
                    if (isBlank(System.getenv("DB_USER"))) {
                        System.setProperty("spring.datasource.username", parts[0]);
                    }
                    if (isBlank(System.getenv("DB_PASSWORD"))) {
                        System.setProperty("spring.datasource.password", parts[1]);
                    }
                }
                System.setProperty("app.db.diagnostic", "Configured via URL host=" + host);
                System.out.println("[Startup] Configured JDBC from URL host=" + host);
            } catch (Exception e) {
                System.setProperty("app.db.diagnostic", "Failed to parse DATABASE_URL: " + e.getMessage());
                System.err.println("[Startup] Failed to parse DATABASE_URL: " + e.getMessage());
            }
        } else {
            System.setProperty("app.db.diagnostic", "Unsupported DATABASE_URL format (must start with postgresql:// or jdbc:postgresql://)");
        }
    }

    private static String firstNonBlank(String... values) {
        for (String v : values) {
            if (!isBlank(v)) {
                return v.trim();
            }
        }
        return null;
    }

    private static boolean isBlank(String s) {
        return s == null || s.trim().isEmpty();
    }
}
