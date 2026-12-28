# Smart Shop Management System

A complete, multi-user Shop Management System with **Admin** and **Customer** accounts only (no employee accounts or permissions), persistent JSON File I/O storage, real-time inventory synchronization, POS checkout, analytics & CSV/PDF reports, and beginner-friendly manual DSA implementations.

## Running the App

```bash
npm install
npm run dev
```

The app runs on `http://localhost:3000`. All data is persisted atomically in JSON files inside `/data/`.

### Accounts & Security
- **Admin Signup**: Requires an authorization key validated strictly on the backend (`ADMIN_AUTH_KEY` env var; defaults to `dsa` in local preview). Never exposed in frontend code.
- **Customer Signup**: Name, email, and password saved persistently in `data/customers.json` using per-user salted `scrypt` password hashes.
- **Guest Checkout**: Guests can browse and order without signing in and receive a unique `orderRef` plus a private `trackingToken`.
- **Sessions**: Server-verified `Authorization: Bearer` tokens stored strictly in React memory.

## Exact Project Structure (Current Full-Stack App)

```text
smart-shop-management-system/
├── server.ts                  # Express backend, auth, RBAC, REST APIs, Vite middleware
├── server/
│   ├── dsa.ts                 # Arrays, Strings, Stack, Queue, HashMap, HashSet, Searches & Sorts
│   └── store.ts               # Safe atomic JSON File I/O across 11 persistent files
├── data/                      # Auto-created persistent JSON storage
│   ├── admins.json
│   ├── customers.json
│   ├── products.json
│   ├── categories.json
│   ├── suppliers.json
│   ├── inventory_history.json
│   ├── orders.json
│   ├── order_history.json
│   ├── payments.json
│   ├── sales.json
│   ├── notifications.json
│   └── uploads/               # Safely confined uploaded product images
└── src/
    ├── App.tsx                # Root router (Storefront vs Admin Portal), Auth & Toast state
    ├── types.ts               # Shared TypeScript interfaces
    ├── index.css              # Tailwind CSS v4 + print styles for receipts/PDF reports
    ├── lib/api.ts             # API client, in-memory token, formatters, CSV export helper
    └── components/
        ├── ProductVisual.tsx  # Product image with graceful category fallback
        ├── AuthModal.tsx      # Customer / Admin login & signup modal
        ├── Storefront.tsx     # Shopping website, PDP, Cart, Guest Tracking, Customer Dashboard
        ├── AdminPortal.tsx    # Admin sidebar, Overview, Inventory (CRUD + Undo), Orders (Queue)
        └── AdminOperations.tsx# POS, Sales/Reports (CSV/PDF), Notifications, DSA Explorer, Meta
```

## Equivalent Beginner-Friendly Java Structure (Evolving Your Prototype)

If migrating back to your pure Java `HttpServer` repository:

```text
smart-shop-management-system11/
├── frontend/
│   ├── index.html
│   ├── style.css
│   └── app.js
├── src/
│   ├── Main.java              # HttpServer routes + static file server + Auth middleware
│   ├── Models.java            # Product, Sale, Order, Admin, Customer, Notification OOP classes
│   ├── JsonStore.java         # Atomic File I/O (write temp file -> Files.move REPLACE_EXISTING)
│   └── ShopDSA.java           # Arrays, Stack, Queue, HashMap, HashSet, Linear/Binary Search, 3 Sorts
├── data/                      # Same 11 JSON files listed above
└── out/                       # Compiled .class files
```

## Phased Implementation Plan

1. **Phase 1 — Data Layer & Core DSA (`server/dsa.ts`, `server/store.ts`)**: Define OOP data models, atomic JSON File I/O across 11 files, password hashing (`scrypt`), and manual DSA classes (`UndoStack`, `OrderQueue`, `ProductHashMap`, `UniqueHashSet`, Linear/Binary Search, Bubble/Selection/Insertion Sort).
2. **Phase 2 — Backend API & Auth (`server.ts`)**: Build Admin/Customer authentication (backend-validated `ADMIN_AUTH_KEY`), owner-scoped customer endpoints, guest order tracking tokens, inventory validation, one-time stock deduction/cancellation restoration, POS checkout, analytics, CSV export, and DSA endpoints.
3. **Phase 3 — Customer Storefront (`Storefront.tsx`)**: Separate shopping UI with catalogue search, category filters, manual DSA sorting selector, product detail view, slide-over cart/checkout, guest tracking page, and private customer dashboard.
4. **Phase 4 — Admin Portal (`AdminPortal.tsx`, `AdminOperations.tsx`)**: Dark-slate dashboard with KPIs and 7-day chart, 6-tab inventory CRUD with image uploads and LIFO Undo, orders with FIFO queue dequeue, POS with printable receipts, reports with CSV/PDF export, notifications, and live DSA Explorer.
5. **Phase 5 — Verification & Persistence Audit**: Test signup/login, admin key check, checkout, expired/out-of-stock blocking, order cancellation stock restoration, POS sync, CSV export, and restart persistence.

## DSA Coverage (University Viva Reference)

| Concept | Implementation | Where Used in Shop |
| --- | --- | --- |
| Arrays & Strings | `Product[]`, manual `compareStrings()` | Inventory storage, name sorting, order items |
| Stack (LIFO) | `UndoStack` (`push`, `pop`, `peek`) | Undo recent admin add/edit/delete product actions |
| Queue (FIFO) | `OrderQueue` (`enqueue`, `dequeue`, `peek`) | Process customer orders first-come, first-served |
| HashMap | `ProductHashMap` (`put`, `get`, `containsKey`) | Fast product lookup by ID |
| HashSet | `UniqueHashSet` (`add`, `contains`, `remove`) | Block duplicate product SKUs |
| Linear Search | `linearSearchProducts()` | Search products by name, SKU, category, or ID |
| Binary Search | `binarySearchById()` (sorts copy first) | Step-by-step ID lookup in DSA Explorer |
| Bubble Sort | `bubbleSortProducts()` | Sort products by price/name with swap count |
| Selection Sort | `selectionSortProducts()` | Sort products by name/price/quantity |
| Insertion Sort | `insertionSortProducts()` | Sort products by price/name and prep for Binary Search |
