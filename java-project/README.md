# Smart Shop Management System — Upgraded Pure Java Edition

This folder contains the upgraded version of your original GitHub repository (`smart-shop-management-system11`), where **Java handles all core logic**: authentication, authorization key gate, RBAC, persistent JSON File I/O across 11 files, inventory sync, expiry blocking, order queue, admin undo stack, POS, sales reports, CSV export, and all beginner-friendly DSA algorithms.

**Zero external JAR libraries required** — pure JDK 17+ (`com.sun.net.httpserver.HttpServer`).

## Project Structure

```text
java-project/
├── src/
│   ├── Main.java         # HttpServer routes, static serving, auth/RBAC middleware
│   ├── Models.java       # OOP classes (Admin, Customer, Product, Order, Sale, etc.)
│   ├── ShopDSA.java      # Arrays, Strings, Stack, Queue, HashMap, HashSet, Linear/Binary Search, 3 Sorts
│   ├── ShopStore.java    # Loads/saves all 11 JSON files in ./data/ + seeds initial stock
│   ├── JsonUtil.java     # Zero-dependency JSON parser + atomic temp-file writes
│   └── SecurityUtil.java # Salted SHA-256 password hashing, timing-safe key & token checks
├── frontend/
│   ├── index.html        # Customer storefront + Sign In modal (Customer | Admin) + Admin portal
│   ├── style.css         # Responsive stylesheet + print rules for receipts/PDF reports
│   └── app.js            # Vanilla JS connected to Main.java at http://localhost:8080
└── data/                 # Auto-created JSON files on first run
    ├── admins.json
    ├── customers.json
    ├── products.json
    ├── categories.json
    ├── suppliers.json
    ├── inventory_history.json
    ├── orders.json
    ├── order_history.json
    ├── payments.json
    ├── sales.json
    └── notifications.json
```

## Compile & Run (Pure Java)

```bash
cd java-project
javac -d out src/*.java
java -cp out Main
```

Then open **http://localhost:8080**.

- **Admin Authorization Key**: Verified strictly inside `SecurityUtil.java` (override via the `ADMIN_AUTH_KEY` environment variable). Asked **before** both Admin sign-in and sign-up; wrong key returns: *"You are not authorized as admin. Please sign in or sign up as a customer."*
- **Top Bar**: Clean customer header with no `Admin` tab. Open **Sign In** → **Admin** tab (or the quiet **Admin Portal** footer link).
