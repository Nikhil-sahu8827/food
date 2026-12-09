package com.restaurant;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

import java.net.URI;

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
        String rawUrl = firstNonBlank(
                System.getenv("DATABASE_URL"),
                System.getenv("POSTGRES_URL"),
                System.getenv("DATABASE_URL_UNPOOLED"),
                System.getenv("POSTGRES_URL_NON_POOLING"),
                System.getenv("POSTGRES_PRISMA_URL")
        );

        String pgHost = System.getenv("PGHOST");
        String port = System.getenv("PORT");
        System.out.println("[Startup] PORT=" + (port != null ? port : "default")
                + ", DB_URL_SET=" + (rawUrl != null)
                + ", DB_HOST_SET=" + (!isBlank(System.getenv("DB_HOST")) || !isBlank(pgHost)));

        if (rawUrl == null && !isBlank(pgHost)) {
            String pgPort = firstNonBlank(System.getenv("PGPORT"), "5432");
            String pgDb = firstNonBlank(System.getenv("PGDATABASE"), "neondb");
            String jdbcUrl = "jdbc:postgresql://" + pgHost.trim() + ":" + pgPort + "/" + pgDb + "?sslmode=require";
            System.setProperty("spring.datasource.url", jdbcUrl);
            if (!isBlank(System.getenv("PGUSER")) && isBlank(System.getenv("DB_USER"))) {
                System.setProperty("spring.datasource.username", System.getenv("PGUSER").trim());
            }
            if (!isBlank(System.getenv("PGPASSWORD")) && isBlank(System.getenv("DB_PASSWORD"))) {
                System.setProperty("spring.datasource.password", System.getenv("PGPASSWORD"));
            }
            System.out.println("[Startup] Configured JDBC from PGHOST=" + pgHost.trim());
            return;
        }

        if (rawUrl == null) {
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
                System.out.println("[Startup] Configured JDBC from URL host=" + host);
            } catch (Exception e) {
                System.err.println("[Startup] Failed to parse DATABASE_URL: " + e.getMessage());
            }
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
