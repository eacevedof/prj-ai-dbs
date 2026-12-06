CREATE TABLE customers (id INTEGER PRIMARY KEY, name TEXT NOT NULL, notes TEXT, avatar BLOB, score REAL);
CREATE TABLE orders (id INTEGER PRIMARY KEY, customer_id INTEGER NOT NULL, total INTEGER);
CREATE INDEX orders_customer_idx ON orders (customer_id);
CREATE VIEW v_customers AS SELECT id, name FROM customers;
INSERT INTO customers VALUES (1, 'O''Brien', 'line1' || char(10) || 'line2', X'00FF10', 1.5);
INSERT INTO customers VALUES (2, 'Ana', NULL, NULL, NULL);
INSERT INTO orders VALUES (1, 1, 100);
