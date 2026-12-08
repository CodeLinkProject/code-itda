package com.codeitda.mycode;

import com.codeitda.github.GithubCollector.Snapshot;
import com.codeitda.github.GithubCollector.Source;
import java.util.List;

final class MyCodeSample {
    static final String REPOSITORY = "codeitda-sample/database";
    private MyCodeSample() {}

    static Snapshot snapshot() {
        return new Snapshot(REPOSITORY, "main", "/", "0000000000000000000000000000000000000001", List.of(
            file("sql/schema.sql", "sql", """
                CREATE TABLE customers (
                    customer_id BIGINT NOT NULL PRIMARY KEY,
                    display_name VARCHAR(120) NOT NULL
                );
                CREATE TABLE orders (
                    order_id BIGINT NOT NULL PRIMARY KEY,
                    customer_id BIGINT NOT NULL,
                    total DECIMAL(12, 2) NOT NULL,
                    FOREIGN KEY (customer_id) REFERENCES customers(customer_id)
                );
                """),
            file("sql/order-report.sql", "sql", """
                SELECT c.display_name, o.total
                FROM customers c
                JOIN orders o ON c.customer_id = o.customer_id
                WHERE o.total > 100;
                """),
            file("sql/checkout.sql", "sql", """
                START TRANSACTION;
                INSERT INTO orders (order_id, customer_id, total) VALUES (1, 2, 100);
                UPDATE orders SET total = 120 WHERE order_id = 1;
                COMMIT;
                """),
            file("src/navigation.js", "js", """
                const selected = ['home', 'profile'];
                const join = selected.join(' / ');
                const pivot = { x: 2, y: 4 };
                export { join, pivot };
                """)
        ), 0, false);
    }

    private static Source file(String path, String language, String text) {
        return new Source(path, text, language, "0000000000000000000000000000000000000000");
    }
}
