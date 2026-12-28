import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.*;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.Executors;

/**
 * Upgraded Smart Shop Management System — Pure Java Backend (JDK HttpServer).
 * Runs at http://localhost:8080 and serves ./frontend/ + all /api/* routes.
 */
public class Main {

    private static ShopStore store;
    private static final Path FRONTEND = Paths.get("frontend").toAbsolutePath().normalize();
    private static final String UNAUTHORIZED_ADMIN =
            "You are not authorized as admin. Please sign in or sign up as a customer.";
    private static final Set<String> VALID_STATUSES = Set.of(
            "Pending", "Confirmed", "Processing", "Packed",
            "Shipped", "Out for Delivery", "Delivered", "Cancelled"
    );

    public static void main(String[] args) throws Exception {
        store = new ShopStore();
        HttpServer server = HttpServer.create(new InetSocketAddress(8080), 0);
        server.createContext("/", Main::handle);
        server.setExecutor(Executors.newCachedThreadPool());
        server.start();
        System.out.println("Smart Shop (Java) running at http://localhost:8080");
    }

    private static void handle(HttpExchange ex) throws IOException {
        String path = ex.getRequestURI().getPath();
        String method = ex.getRequestMethod();
        try {
            if (path.startsWith("/api/uploads/") && "GET".equals(method)) {
                serveUpload(ex, path.substring("/api/uploads/".length()));
            } else if (path.startsWith("/api/")) {
                routeApi(ex, path, method);
            } else {
                serveFrontend(ex, path);
            }
        } catch (Exception e) {
            sendJson(ex, 400, "{\"error\":" + JsonUtil.q(e.getMessage() == null ? "Invalid request." : e.getMessage()) + "}");
        }
    }

    private static void routeApi(HttpExchange ex, String path, String method) throws IOException {
        // ---- AUTH ----
        if (path.equals("/api/auth/admin/verify-key") && "POST".equals(method)) {
            Map<String, Object> b = readJson(ex);
            String key = JsonUtil.str(b, "authKey", "").trim();
            if (!SecurityUtil.safeEquals(key, SecurityUtil.getAdminAuthKey())) {
                sendJson(ex, 403, errorJson(UNAUTHORIZED_ADMIN));
                return;
            }
            sendJson(ex, 200, "{\"authorized\":true}");
            return;
        }
        if (path.equals("/api/auth/admin/signup") && "POST".equals(method)) { adminSignup(ex); return; }
        if (path.equals("/api/auth/admin/login") && "POST".equals(method)) { adminLogin(ex); return; }
        if (path.equals("/api/auth/customer/signup") && "POST".equals(method)) { customerSignup(ex); return; }
        if (path.equals("/api/auth/customer/login") && "POST".equals(method)) { customerLogin(ex); return; }
        if (path.equals("/api/auth/me") && "GET".equals(method)) { authMe(ex); return; }
        if (path.equals("/api/auth/logout") && "POST".equals(method)) {
            SecurityUtil.destroySession(ex.getRequestHeaders().getFirst("Authorization"));
            sendJson(ex, 200, "{\"message\":\"Signed out.\"}");
            return;
        }

        // ---- PUBLIC STOREFRONT ----
        if (path.equals("/api/categories") && "GET".equals(method)) { sendCategories(ex); return; }
        if (path.equals("/api/products") && "GET".equals(method)) { listProducts(ex, false); return; }
        if (path.equals("/api/orders") && "POST".equals(method)) { placeOrder(ex); return; }
        if (path.equals("/api/orders/track") && "GET".equals(method)) { trackOrder(ex); return; }

        // ---- CUSTOMER ONLY ----
        if (path.equals("/api/customer/profile") && "PUT".equals(method)) { updateCustomerProfile(ex); return; }
        if (path.equals("/api/customer/orders") && "GET".equals(method)) { listCustomerOrders(ex); return; }

        // ---- ADMIN ONLY ----
        if (path.startsWith("/api/admin/")) {
            SecurityUtil.Session s = SecurityUtil.getSession(ex.getRequestHeaders().getFirst("Authorization"));
            if (s == null || !"admin".equals(s.role)) {
                sendJson(ex, 403, errorJson("Admin access required."));
                return;
            }
            if (path.equals("/api/admin/dashboard") && "GET".equals(method)) { sendDashboard(ex); return; }
            if (path.equals("/api/admin/products") && "GET".equals(method)) { listProducts(ex, true); return; }
            if (path.equals("/api/admin/products") && "POST".equals(method)) { addProduct(ex, s); return; }
            if (path.startsWith("/api/admin/products/") && "PUT".equals(method)) {
                updateProduct(ex, s, Integer.parseInt(path.substring("/api/admin/products/".length())));
                return;
            }
            if (path.startsWith("/api/admin/products/") && "DELETE".equals(method)) {
                deleteProduct(ex, s, Integer.parseInt(path.substring("/api/admin/products/".length())));
                return;
            }
            if (path.equals("/api/admin/undo") && "POST".equals(method)) { undoLastAction(ex); return; }
            if (path.equals("/api/admin/orders") && "GET".equals(method)) { listAdminOrders(ex); return; }
            if (path.equals("/api/admin/orders/dequeue") && "POST".equals(method)) { dequeueOrder(ex, s); return; }
            if (path.matches("/api/admin/orders/\\d+/status") && "PATCH".equals(method)) {
                int id = Integer.parseInt(path.split("/")[4]);
                updateOrderStatus(ex, s, id);
                return;
            }
            if (path.equals("/api/admin/pos/checkout") && "POST".equals(method)) { posCheckout(ex, s); return; }
            if (path.equals("/api/admin/sales") && "GET".equals(method)) { sendSalesReport(ex); return; }
            if (path.equals("/api/admin/sales/export-csv") && "GET".equals(method)) { exportSalesCsv(ex); return; }
            if (path.equals("/api/admin/notifications") && "GET".equals(method)) { sendNotifications(ex); return; }
            if (path.equals("/api/admin/notifications/read-all") && "PATCH".equals(method)) {
                for (Models.Notification n : store.notifications) n.read = true;
                store.saveNotifications();
                sendJson(ex, 200, "{\"message\":\"Marked all read.\"}");
                return;
            }
            if (path.equals("/api/admin/dsa/status") && "GET".equals(method)) { sendDsaStatus(ex); return; }
            if (path.equals("/api/admin/dsa/linear-search") && "GET".equals(method)) { dsaLinear(ex); return; }
            if (path.equals("/api/admin/dsa/binary-search") && "GET".equals(method)) { dsaBinary(ex); return; }
            if (path.equals("/api/admin/dsa/sort") && "GET".equals(method)) { dsaSort(ex); return; }
            if (path.equals("/api/admin/dsa/hashmap") && "GET".equals(method)) { dsaHashMap(ex); return; }
            if (path.equals("/api/admin/dsa/hashset") && "GET".equals(method)) { dsaHashSet(ex); return; }
            if (path.equals("/api/admin/inventory-history") && "GET".equals(method)) { sendInventoryHistory(ex); return; }
            if (path.equals("/api/admin/customers") && "GET".equals(method)) { sendCustomers(ex); return; }
        }

        sendJson(ex, 404, errorJson("Route not found."));
    }

    // ---------- AUTH HANDLERS ----------
    private static void adminSignup(HttpExchange ex) throws IOException {
        Map<String, Object> b = readJson(ex);
        String key = JsonUtil.str(b, "authKey", "").trim();
        if (!SecurityUtil.safeEquals(key, SecurityUtil.getAdminAuthKey())) {
            sendJson(ex, 403, errorJson(UNAUTHORIZED_ADMIN)); return;
        }
        String name = JsonUtil.str(b, "name", "").trim();
        String email = JsonUtil.str(b, "email", "").trim().toLowerCase();
        String pw = JsonUtil.str(b, "password", "");
        if (name.isEmpty() || email.isEmpty() || pw.length() < 6) {
            sendJson(ex, 400, errorJson("Name, email, and password (min 6 chars) are required.")); return;
        }
        for (Models.Admin a : store.admins) {
            if (a.email.equals(email)) { sendJson(ex, 409, errorJson("Admin email already exists.")); return; }
        }
        int id = store.admins.isEmpty() ? 1 : store.admins.get(store.admins.size() - 1).id + 1;
        Models.Admin admin = new Models.Admin(id, name, email, SecurityUtil.hashPassword(pw), ShopStore.nowIso());
        store.admins.add(admin);
        store.saveAdmins();
        String token = SecurityUtil.createSession(admin.id, "admin");
        sendJson(ex, 201, "{\"token\":" + JsonUtil.q(token) + ",\"user\":{\"id\":" + admin.id + ",\"name\":" + JsonUtil.q(admin.name) + ",\"email\":" + JsonUtil.q(admin.email) + ",\"role\":\"admin\"}}");
    }

    private static void adminLogin(HttpExchange ex) throws IOException {
        Map<String, Object> b = readJson(ex);
        String key = JsonUtil.str(b, "authKey", "").trim();
        if (!SecurityUtil.safeEquals(key, SecurityUtil.getAdminAuthKey())) {
            sendJson(ex, 403, errorJson(UNAUTHORIZED_ADMIN)); return;
        }
        String email = JsonUtil.str(b, "email", "").trim().toLowerCase();
        String pw = JsonUtil.str(b, "password", "");
        for (Models.Admin a : store.admins) {
            if (a.email.equals(email) && SecurityUtil.verifyPassword(pw, a.passwordHash)) {
                String token = SecurityUtil.createSession(a.id, "admin");
                sendJson(ex, 200, "{\"token\":" + JsonUtil.q(token) + ",\"user\":{\"id\":" + a.id + ",\"name\":" + JsonUtil.q(a.name) + ",\"email\":" + JsonUtil.q(a.email) + ",\"role\":\"admin\"}}");
                return;
            }
        }
        sendJson(ex, 401, errorJson("Invalid email or password."));
    }

    private static void customerSignup(HttpExchange ex) throws IOException {
        Map<String, Object> b = readJson(ex);
        String name = JsonUtil.str(b, "name", "").trim();
        String email = JsonUtil.str(b, "email", "").trim().toLowerCase();
        String pw = JsonUtil.str(b, "password", "");
        String phone = JsonUtil.str(b, "phone", "").trim();
        if (name.isEmpty() || !email.contains("@") || pw.length() < 6) {
            sendJson(ex, 400, errorJson("Name, valid email, and password (min 6 chars) are required.")); return;
        }
        for (Models.Customer c : store.customers) {
            if (c.email.equals(email)) { sendJson(ex, 409, errorJson("Customer email already registered.")); return; }
        }
        int id = store.customers.isEmpty() ? 1 : store.customers.get(store.customers.size() - 1).id + 1;
        Models.Customer c = new Models.Customer(id, name, email, SecurityUtil.hashPassword(pw), phone, ShopStore.nowIso());
        store.customers.add(c);
        store.saveCustomers();
        String token = SecurityUtil.createSession(c.id, "customer");
        sendJson(ex, 201, "{\"token\":" + JsonUtil.q(token) + ",\"user\":" + customerPublicJson(c) + "}");
    }

    private static void customerLogin(HttpExchange ex) throws IOException {
        Map<String, Object> b = readJson(ex);
        String email = JsonUtil.str(b, "email", "").trim().toLowerCase();
        String pw = JsonUtil.str(b, "password", "");
        for (Models.Customer c : store.customers) {
            if (c.email.equals(email) && SecurityUtil.verifyPassword(pw, c.passwordHash)) {
                String token = SecurityUtil.createSession(c.id, "customer");
                sendJson(ex, 200, "{\"token\":" + JsonUtil.q(token) + ",\"user\":" + customerPublicJson(c) + "}");
                return;
            }
        }
        sendJson(ex, 401, errorJson("Invalid email or password."));
    }

    private static void authMe(HttpExchange ex) throws IOException {
        SecurityUtil.Session s = SecurityUtil.getSession(ex.getRequestHeaders().getFirst("Authorization"));
        if (s == null) { sendJson(ex, 401, errorJson("Not signed in.")); return; }
        if ("admin".equals(s.role)) {
            for (Models.Admin a : store.admins) {
                if (a.id == s.userId) {
                    sendJson(ex, 200, "{\"user\":{\"id\":" + a.id + ",\"name\":" + JsonUtil.q(a.name) + ",\"email\":" + JsonUtil.q(a.email) + ",\"role\":\"admin\"}}");
                    return;
                }
            }
        } else {
            for (Models.Customer c : store.customers) {
                if (c.id == s.userId) { sendJson(ex, 200, "{\"user\":" + customerPublicJson(c) + "}"); return; }
            }
        }
        sendJson(ex, 401, errorJson("Session expired."));
    }

    private static String customerPublicJson(Models.Customer c) {
        return "{\"id\":" + c.id + ",\"name\":" + JsonUtil.q(c.name) + ",\"email\":" + JsonUtil.q(c.email)
                + ",\"phone\":" + JsonUtil.q(c.phone) + ",\"role\":\"customer\",\"addresses\":"
                + store.addressesJson(c.addresses) + "}";
    }

    // ---------- PRODUCTS & INVENTORY ----------
    private static void listProducts(HttpExchange ex, boolean adminMode) throws IOException {
        Map<String, String> q = queryParams(ex);
        String search = q.getOrDefault("search", "").trim();
        String category = q.getOrDefault("category", "All");
        String tab = q.getOrDefault("tab", "all");
        String by = q.getOrDefault("sortBy", "id");
        boolean desc = "desc".equalsIgnoreCase(q.getOrDefault("sortOrder", "asc"));
        String algo = q.getOrDefault("algorithm", "bubble");

        ShopDSA.LinearSearchResult searched = ShopDSA.linearSearch(store.products, store.productCount, search);
        List<Models.Product> filtered = new ArrayList<>();
        for (Models.Product p : searched.matches) {
            if (!"All".equals(category) && !p.category.equals(category)) continue;
            if (adminMode) {
                if ("available".equals(tab) && (p.quantity <= 0 || store.isExpired(p))) continue;
                if ("low_stock".equals(tab) && !store.isLowStock(p)) continue;
                if ("out_of_stock".equals(tab) && p.quantity != 0) continue;
                if ("expired".equals(tab) && !store.isExpired(p)) continue;
                if ("expiring_soon".equals(tab) && !store.isExpiringSoon(p)) continue;
            }
            filtered.add(p);
        }

        Models.Product[] temp = filtered.toArray(new Models.Product[0]);
        ShopDSA.SortResult sorted = ShopDSA.sort(temp, temp.length, algo, by, desc);

        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < sorted.items.length; i++) {
            if (i > 0) sb.append(",");
            sb.append(store.productJson(sorted.items[i]));
        }
        sendJson(ex, 200, sb.append("]").toString());
    }

    private static void addProduct(HttpExchange ex, SecurityUtil.Session s) throws IOException {
        Map<String, Object> b = readJson(ex);
        String name = JsonUtil.str(b, "name", "").trim();
        String sku = JsonUtil.str(b, "sku", "").trim().toUpperCase();
        double price = JsonUtil.numDbl(b, "price", -1);
        int qty = JsonUtil.numInt(b, "quantity", -1);

        if (name.isEmpty() || sku.isEmpty() || price < 0 || qty < 0) {
            sendJson(ex, 400, errorJson("Valid name, SKU, price, and quantity are required.")); return;
        }
        if (store.index.containsSku(sku)) {
            sendJson(ex, 409, errorJson("Duplicate SKU '" + sku + "' blocked by HashSet.")); return;
        }
        String now = ShopStore.nowIso();
        Models.Product p = new Models.Product(
                store.nextProductId(), sku, name,
                JsonUtil.str(b, "category", "General"),
                JsonUtil.str(b, "description", ""),
                JsonUtil.numDbl(b, "purchasePrice", 0), price, qty,
                JsonUtil.numInt(b, "lowStockThreshold", 5),
                JsonUtil.numInt(b, "supplierId", 0),
                JsonUtil.str(b, "supplierName", "Direct"),
                JsonUtil.str(b, "batchNo", "B-" + System.currentTimeMillis() % 10000),
                JsonUtil.str(b, "mfgDate", ""),
                JsonUtil.str(b, "expiryDate", ""),
                JsonUtil.str(b, "imageUrl", ""), now, now
        );
        store.products[store.productCount++] = p;
        store.saveProducts();
        store.logInventory(p, qty, 0, "Product added", adminName(s.userId));
        store.undoStack.push(new Models.UndoAction("ADD_PRODUCT", "Added " + p.name, null, p.id, now));
        store.refreshAlerts();
        sendJson(ex, 201, "{\"message\":\"Product added.\",\"product\":" + store.productJson(p) + "}");
    }

    private static void updateProduct(HttpExchange ex, SecurityUtil.Session s, int id) throws IOException {
        int idx = store.findProductArrayIndex(id);
        if (idx == -1) { sendJson(ex, 404, errorJson("Product not found.")); return; }
        Models.Product existing = store.products[idx];
        Models.Product snap = existing.copy();
        Map<String, Object> b = readJson(ex);
        String newSku = JsonUtil.str(b, "sku", existing.sku).trim().toUpperCase();
        if (!newSku.equalsIgnoreCase(existing.sku) && store.index.containsSku(newSku)) {
            sendJson(ex, 409, errorJson("Duplicate SKU blocked by HashSet.")); return;
        }
        int prevQty = existing.quantity;
        existing.name = JsonUtil.str(b, "name", existing.name).trim();
        existing.sku = newSku;
        existing.category = JsonUtil.str(b, "category", existing.category);
        existing.price = JsonUtil.numDbl(b, "price", existing.price);
        existing.purchasePrice = JsonUtil.numDbl(b, "purchasePrice", existing.purchasePrice);
        existing.quantity = Math.max(0, JsonUtil.numInt(b, "quantity", existing.quantity));
        existing.lowStockThreshold = Math.max(0, JsonUtil.numInt(b, "lowStockThreshold", existing.lowStockThreshold));
        existing.expiryDate = JsonUtil.str(b, "expiryDate", existing.expiryDate);
        existing.updatedAt = ShopStore.nowIso();
        store.saveProducts();
        if (prevQty != existing.quantity) {
            store.logInventory(existing, existing.quantity - prevQty, prevQty, "Manual update", adminName(s.userId));
        }
        store.undoStack.push(new Models.UndoAction("UPDATE_PRODUCT", "Updated " + snap.name, snap, 0, ShopStore.nowIso()));
        store.refreshAlerts();
        sendJson(ex, 200, "{\"message\":\"Product updated.\",\"product\":" + store.productJson(existing) + "}");
    }

    private static void deleteProduct(HttpExchange ex, SecurityUtil.Session s, int id) throws IOException {
        int idx = store.findProductArrayIndex(id);
        if (idx == -1) { sendJson(ex, 404, errorJson("Product not found.")); return; }
        Models.Product removed = store.products[idx];
        store.deleteProductAt(idx);
        store.saveProducts();
        store.logInventory(removed, -removed.quantity, removed.quantity, "Product deleted", adminName(s.userId));
        store.undoStack.push(new Models.UndoAction("DELETE_PRODUCT", "Deleted " + removed.name, removed, 0, ShopStore.nowIso()));
        sendJson(ex, 200, "{\"message\":\"Product deleted.\"}");
    }

    private static void undoLastAction(HttpExchange ex) throws IOException {
        Models.UndoAction act = store.undoStack.pop();
        if (act == null) { sendJson(ex, 400, errorJson("Undo stack is empty.")); return; }
        if ("ADD_PRODUCT".equals(act.actionType)) {
            int idx = store.findProductArrayIndex(act.createdProductId);
            if (idx != -1) { store.deleteProductAt(idx); store.saveProducts(); }
        } else if ("UPDATE_PRODUCT".equals(act.actionType) && act.previousProduct != null) {
            int idx = store.findProductArrayIndex(act.previousProduct.id);
            if (idx != -1) { store.products[idx] = act.previousProduct; store.saveProducts(); }
        } else if ("DELETE_PRODUCT".equals(act.actionType) && act.previousProduct != null) {
            store.products[store.productCount++] = act.previousProduct;
            store.saveProducts();
        }
        sendJson(ex, 200, "{\"message\":\"Undid: " + JsonUtil.esc(act.label) + "\",\"remaining\":" + store.undoStack.size() + "}");
    }

    // ---------- ORDERS, FIFO QUEUE & POS ----------
    private static void placeOrder(HttpExchange ex) throws IOException {
        SecurityUtil.Session s = SecurityUtil.getSession(ex.getRequestHeaders().getFirst("Authorization"));
        Map<String, Object> b = readJson(ex);
        List<Object> rawItems = JsonUtil.asList(b.get("items"));
        if (rawItems.isEmpty()) { sendJson(ex, 400, errorJson("Your bag is empty.")); return; }

        String name = JsonUtil.str(b, "customerName", "").trim();
        String phone = JsonUtil.str(b, "customerPhone", "").trim();
        String address = JsonUtil.str(b, "shippingAddress", "").trim();
        if (name.isEmpty() || phone.isEmpty() || address.isEmpty()) {
            sendJson(ex, 400, errorJson("Name, phone, and address are required.")); return;
        }

        List<Models.OrderItem> items = new ArrayList<>();
        double subtotal = 0;
        for (Object o : rawItems) {
            Map<String, Object> im = JsonUtil.asObj(o);
            int pid = JsonUtil.numInt(im, "productId", 0);
            int qty = JsonUtil.numInt(im, "quantity", 0);
            Models.Product p = store.index.get(pid);
            if (p == null || qty <= 0) { sendJson(ex, 400, errorJson("Invalid cart item.")); return; }
            if (store.isExpired(p)) { sendJson(ex, 400, errorJson(p.name + " is expired.")); return; }
            if (qty > p.quantity) { sendJson(ex, 400, errorJson("Insufficient stock for " + p.name)); return; }
            double line = ShopStore.round2(p.price * qty);
            subtotal += line;
            items.add(new Models.OrderItem(p.id, p.sku, p.name, p.price, qty, line));
        }

        double tax = ShopStore.round2(subtotal * 0.05);
        double total = ShopStore.round2(subtotal + tax);
        String now = ShopStore.nowIso();
        int id = store.orders.isEmpty() ? 1 : store.orders.get(store.orders.size() - 1).id + 1;
        String orderRef = "ORD-" + (2000 + id);
        String token = SecurityUtil.randomHex(12);
        boolean isMember = s != null && "customer".equals(s.role);

        for (Models.OrderItem it : items) {
            Models.Product p = store.index.get(it.productId);
            int prev = p.quantity;
            p.quantity -= it.quantity;
            p.updatedAt = now;
            store.logInventory(p, -it.quantity, prev, "Online order " + orderRef, name);
        }
        store.saveProducts();

        Models.Order ord = new Models.Order();
        ord.id = id;
        ord.orderRef = orderRef;
        ord.trackingToken = token;
        ord.customerId = isMember ? s.userId : 0;
        ord.customerName = name;
        ord.customerEmail = JsonUtil.str(b, "customerEmail", "");
        ord.customerPhone = phone;
        ord.shippingAddress = address;
        ord.isGuest = !isMember;
        ord.items = items;
        ord.subtotal = ShopStore.round2(subtotal);
        ord.tax = tax;
        ord.total = total;
        ord.paymentMethod = JsonUtil.str(b, "paymentMethod", "Cash on Delivery");
        ord.status = "Pending";
        ord.stockDeducted = true;
        ord.stockRestored = false;
        ord.createdAt = now;
        ord.updatedAt = now;
        ord.timeline.add(new Models.TimelineEvent("Pending", "Order placed and stock reserved.", now));
        store.orders.add(ord);
        store.saveOrders();
        store.orderQueue.enqueue(orderRef);

        store.payments.add(new Models.Payment(store.payments.size() + 1, "online", orderRef, ord.paymentMethod, total, "Pending", now));
        store.savePayments();
        store.addNotification("new_order", "New order " + orderRef, name + " placed Rs. " + total);
        store.refreshAlerts();

        sendJson(ex, 201, "{\"message\":\"Order placed.\",\"order\":" + store.orderJson(ord, true) + "}");
    }

    private static void trackOrder(HttpExchange ex) throws IOException {
        Map<String, String> q = queryParams(ex);
        String ref = q.getOrDefault("ref", "").trim().toUpperCase();
        String token = q.getOrDefault("token", "").trim();
        for (Models.Order o : store.orders) {
            if (o.orderRef.equalsIgnoreCase(ref) && SecurityUtil.safeEquals(token, o.trackingToken)) {
                sendJson(ex, 200, "{\"order\":" + store.orderJson(o, false) + "}");
                return;
            }
        }
        sendJson(ex, 404, errorJson("No matching order for that reference and token."));
    }

    private static void listCustomerOrders(HttpExchange ex) throws IOException {
        SecurityUtil.Session s = SecurityUtil.getSession(ex.getRequestHeaders().getFirst("Authorization"));
        if (s == null || !"customer".equals(s.role)) { sendJson(ex, 403, errorJson("Customer sign-in required.")); return; }
        StringBuilder sb = new StringBuilder("[");
        boolean first = true;
        for (int i = store.orders.size() - 1; i >= 0; i--) {
            Models.Order o = store.orders.get(i);
            if (o.customerId != s.userId) continue;
            if (!first) sb.append(",");
            sb.append(store.orderJson(o, true));
            first = false;
        }
        sendJson(ex, 200, sb.append("]").toString());
    }

    private static void updateCustomerProfile(HttpExchange ex) throws IOException {
        SecurityUtil.Session s = SecurityUtil.getSession(ex.getRequestHeaders().getFirst("Authorization"));
        if (s == null || !"customer".equals(s.role)) { sendJson(ex, 403, errorJson("Customer sign-in required.")); return; }
        Map<String, Object> b = readJson(ex);
        for (Models.Customer c : store.customers) {
            if (c.id == s.userId) {
                c.name = JsonUtil.str(b, "name", c.name).trim();
                c.phone = JsonUtil.str(b, "phone", c.phone).trim();
                store.saveCustomers();
                sendJson(ex, 200, "{\"user\":" + customerPublicJson(c) + ",\"message\":\"Profile updated.\"}");
                return;
            }
        }
        sendJson(ex, 404, errorJson("Customer not found."));
    }

    private static void listAdminOrders(HttpExchange ex) throws IOException {
        StringBuilder sb = new StringBuilder("{\"orders\":[");
        for (int i = store.orders.size() - 1; i >= 0; i--) {
            if (i < store.orders.size() - 1) sb.append(",");
            sb.append(store.orderJson(store.orders.get(i), false));
        }
        sb.append("],\"queue\":").append(stringListJson(store.orderQueue.toList())).append("}");
        sendJson(ex, 200, sb.toString());
    }

    private static void dequeueOrder(HttpExchange ex, SecurityUtil.Session s) throws IOException {
        String ref = store.orderQueue.dequeue();
        if (ref == null) { sendJson(ex, 400, errorJson("FIFO order queue is empty.")); return; }
        for (Models.Order o : store.orders) {
            if (o.orderRef.equals(ref)) {
                o.status = "Processing";
                o.updatedAt = ShopStore.nowIso();
                o.timeline.add(new Models.TimelineEvent("Processing", "Dequeued via FIFO queue.", o.updatedAt));
                store.saveOrders();
                break;
            }
        }
        sendJson(ex, 200, "{\"message\":\"Dequeued " + ref + " for processing.\"}");
    }

    private static void updateOrderStatus(HttpExchange ex, SecurityUtil.Session s, int id) throws IOException {
        Map<String, Object> b = readJson(ex);
        String next = JsonUtil.str(b, "status", "");
        if (!VALID_STATUSES.contains(next)) { sendJson(ex, 400, errorJson("Invalid order status.")); return; }
        Models.Order order = null;
        for (Models.Order o : store.orders) if (o.id == id) order = o;
        if (order == null) { sendJson(ex, 404, errorJson("Order not found.")); return; }

        String prev = order.status;
        String now = ShopStore.nowIso();
        // Restore stock EXACTLY ONCE on cancellation
        if ("Cancelled".equals(next) && order.stockDeducted && !order.stockRestored) {
            for (Models.OrderItem it : order.items) {
                Models.Product p = store.index.get(it.productId);
                if (p != null) {
                    int prevQty = p.quantity;
                    p.quantity += it.quantity;
                    store.logInventory(p, it.quantity, prevQty, "Order " + order.orderRef + " cancelled", adminName(s.userId));
                }
            }
            store.saveProducts();
            order.stockRestored = true;
        }
        order.status = next;
        order.updatedAt = now;
        order.timeline.add(new Models.TimelineEvent(next, "Updated from " + prev + " to " + next, now));
        store.saveOrders();
        store.orderHistory.add(new Models.OrderHistory(store.orderHistory.size() + 1, order.id, order.orderRef, prev, next, "Status update", adminName(s.userId), now));
        store.saveOrderHistory();
        if (!"Pending".equals(next) && !"Confirmed".equals(next)) store.orderQueue.removeByRef(order.orderRef);
        if ("Delivered".equals(next)) recordSaleFromOrder(order);
        sendJson(ex, 200, "{\"message\":\"Updated to " + next + ".\"}");
    }

    private static void recordSaleFromOrder(Models.Order o) {
        for (Models.Sale s : store.sales) if (s.orderRef.equals(o.orderRef)) return;
        Models.Sale sale = new Models.Sale();
        sale.id = store.sales.size() + 1;
        sale.invoiceNo = store.nextInvoiceNo();
        sale.source = "online";
        sale.orderRef = o.orderRef;
        sale.items = o.items;
        sale.subtotal = o.subtotal;
        sale.discount = o.discount;
        sale.tax = o.tax;
        sale.total = o.total;
        sale.paymentMethod = o.paymentMethod;
        sale.customerName = o.customerName;
        sale.dateTime = ShopStore.nowIso();
        store.sales.add(sale);
        store.saveSales();
    }

    private static void posCheckout(HttpExchange ex, SecurityUtil.Session s) throws IOException {
        Map<String, Object> b = readJson(ex);
        List<Object> rawItems = JsonUtil.asList(b.get("items"));
        if (rawItems.isEmpty()) { sendJson(ex, 400, errorJson("Add at least one item.")); return; }
        double discPct = Math.min(100, Math.max(0, JsonUtil.numDbl(b, "discountPercent", 0)));
        double taxPct = Math.min(50, Math.max(0, JsonUtil.numDbl(b, "taxPercent", 5)));

        List<Models.OrderItem> items = new ArrayList<>();
        double subtotal = 0;
        for (Object o : rawItems) {
            Map<String, Object> im = JsonUtil.asObj(o);
            Models.Product p = store.index.get(JsonUtil.numInt(im, "productId", 0));
            int qty = JsonUtil.numInt(im, "quantity", 0);
            if (p == null || qty <= 0 || store.isExpired(p) || qty > p.quantity) {
                sendJson(ex, 400, errorJson("Invalid, expired, or unavailable product in POS cart.")); return;
            }
            double line = ShopStore.round2(p.price * qty);
            subtotal += line;
            items.add(new Models.OrderItem(p.id, p.sku, p.name, p.price, qty, line));
        }
        double disc = ShopStore.round2(subtotal * discPct / 100.0);
        double tax = ShopStore.round2((subtotal - disc) * taxPct / 100.0);
        double total = ShopStore.round2(subtotal - disc + tax);
        int inv = store.nextInvoiceNo();
        String now = ShopStore.nowIso();

        for (Models.OrderItem it : items) {
            Models.Product p = store.index.get(it.productId);
            int prev = p.quantity;
            p.quantity -= it.quantity;
            store.logInventory(p, -it.quantity, prev, "POS #" + inv, adminName(s.userId));
        }
        store.saveProducts();

        Models.Sale sale = new Models.Sale();
        sale.id = store.sales.size() + 1;
        sale.invoiceNo = inv;
        sale.source = "pos";
        sale.orderRef = "POS-" + inv;
        sale.items = items;
        sale.subtotal = ShopStore.round2(subtotal);
        sale.discount = disc;
        sale.tax = tax;
        sale.total = total;
        sale.paymentMethod = JsonUtil.str(b, "paymentMethod", "Cash");
        sale.customerName = JsonUtil.str(b, "customerName", "Walk-in Customer");
        sale.dateTime = now;
        store.sales.add(sale);
        store.saveSales();
        store.addNotification("sale", "POS Sale #" + inv, "Collected Rs. " + total);
        store.refreshAlerts();

        sendJson(ex, 201, "{\"message\":\"POS Sale #" + inv + " completed.\",\"sale\":" + store.saleJson(sale) + "}");
    }

    // ---------- DASHBOARD, REPORTS, NOTIFICATIONS, DSA ----------
    private static void sendDashboard(HttpExchange ex) throws IOException {
        int units = 0, low = 0, out = 0, exp = 0, soon = 0;
        double value = 0, rev = 0;
        for (int i = 0; i < store.productCount; i++) {
            Models.Product p = store.products[i];
            units += p.quantity;
            value += p.quantity * p.price;
            if (p.quantity == 0) out++;
            else if (store.isLowStock(p)) low++;
            if (store.isExpired(p)) exp++;
            else if (store.isExpiringSoon(p)) soon++;
        }
        for (Models.Sale s : store.sales) rev += s.total;
        sendJson(ex, 200, "{\"totalProducts\":" + store.productCount + ",\"totalStockUnits\":" + units
                + ",\"totalInventoryValue\":" + ShopStore.round2(value) + ",\"totalCustomers\":" + store.customers.size()
                + ",\"totalOrders\":" + store.orders.size() + ",\"totalRevenue\":" + ShopStore.round2(rev)
                + ",\"lowStockCount\":" + low + ",\"outOfStockCount\":" + out
                + ",\"expiredCount\":" + exp + ",\"expiringSoonCount\":" + soon + "}");
    }

    private static void sendSalesReport(HttpExchange ex) throws IOException {
        double total = 0, online = 0, pos = 0;
        StringBuilder sb = new StringBuilder("[");
        for (int i = store.sales.size() - 1; i >= 0; i--) {
            Models.Sale s = store.sales.get(i);
            total += s.total;
            if ("online".equals(s.source)) online += s.total; else pos += s.total;
            if (i < store.sales.size() - 1) sb.append(",");
            sb.append(store.saleJson(s));
        }
        sb.append("]");
        sendJson(ex, 200, "{\"totalRevenue\":" + ShopStore.round2(total) + ",\"onlineRevenue\":" + ShopStore.round2(online)
                + ",\"posRevenue\":" + ShopStore.round2(pos) + ",\"transactionCount\":" + store.sales.size() + ",\"sales\":" + sb + "}");
    }

    private static void exportSalesCsv(HttpExchange ex) throws IOException {
        StringBuilder csv = new StringBuilder("Invoice,Reference,Source,Customer,Payment,Total,Date\n");
        for (Models.Sale s : store.sales) {
            csv.append(JsonUtil.csvCell(String.valueOf(s.invoiceNo))).append(",")
               .append(JsonUtil.csvCell(s.orderRef)).append(",")
               .append(JsonUtil.csvCell(s.source)).append(",")
               .append(JsonUtil.csvCell(s.customerName)).append(",")
               .append(JsonUtil.csvCell(s.paymentMethod)).append(",")
               .append(JsonUtil.csvCell(String.valueOf(s.total))).append(",")
               .append(JsonUtil.csvCell(s.dateTime)).append("\n");
        }
        byte[] bytes = csv.toString().getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", "text/csv; charset=UTF-8");
        ex.getResponseHeaders().set("Content-Disposition", "attachment; filename=\"smart-shop-sales.csv\"");
        ex.sendResponseHeaders(200, bytes.length);
        try (OutputStream os = ex.getResponseBody()) { os.write(bytes); }
    }

    private static void sendCategories(HttpExchange ex) throws IOException {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < store.categories.size(); i++) {
            Models.Category c = store.categories.get(i);
            if (i > 0) sb.append(",");
            sb.append("{\"id\":").append(c.id).append(",\"name\":").append(JsonUtil.q(c.name)).append("}");
        }
        sendJson(ex, 200, sb.append("]").toString());
    }

    private static void sendNotifications(HttpExchange ex) throws IOException {
        StringBuilder sb = new StringBuilder("[");
        for (int i = store.notifications.size() - 1; i >= 0; i--) {
            Models.Notification n = store.notifications.get(i);
            if (i < store.notifications.size() - 1) sb.append(",");
            sb.append("{\"id\":").append(n.id).append(",\"title\":").append(JsonUtil.q(n.title))
              .append(",\"message\":").append(JsonUtil.q(n.message)).append(",\"read\":").append(n.read)
              .append(",\"createdAt\":").append(JsonUtil.q(n.createdAt)).append("}");
        }
        sendJson(ex, 200, sb.append("]").toString());
    }

    private static void sendInventoryHistory(HttpExchange ex) throws IOException {
        StringBuilder sb = new StringBuilder("[");
        for (int i = store.inventoryHistory.size() - 1; i >= 0; i--) {
            Models.InventoryHistory h = store.inventoryHistory.get(i);
            if (i < store.inventoryHistory.size() - 1) sb.append(",");
            sb.append("{\"productName\":").append(JsonUtil.q(h.productName)).append(",\"change\":").append(h.change)
              .append(",\"previousQty\":").append(h.previousQty).append(",\"newQty\":").append(h.newQty)
              .append(",\"reason\":").append(JsonUtil.q(h.reason)).append(",\"createdAt\":").append(JsonUtil.q(h.createdAt)).append("}");
        }
        sendJson(ex, 200, sb.append("]").toString());
    }

    private static void sendCustomers(HttpExchange ex) throws IOException {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < store.customers.size(); i++) {
            if (i > 0) sb.append(",");
            sb.append(customerPublicJson(store.customers.get(i)));
        }
        sendJson(ex, 200, sb.append("]").toString());
    }

    private static void sendDsaStatus(HttpExchange ex) throws IOException {
        Models.UndoAction top = store.undoStack.peek();
        String peekOrder = store.orderQueue.peek();
        sendJson(ex, 200, "{\"arrayLength\":" + store.productCount
                + ",\"undoStackSize\":" + store.undoStack.size()
                + ",\"undoPeek\":" + JsonUtil.q(top == null ? "Empty" : top.label)
                + ",\"orderQueueSize\":" + store.orderQueue.size()
                + ",\"orderQueuePeek\":" + JsonUtil.q(peekOrder == null ? "Empty" : peekOrder)
                + ",\"hashSetSize\":" + store.index.skuCount() + "}");
    }

    private static void dsaLinear(HttpExchange ex) throws IOException {
        String q = queryParams(ex).getOrDefault("q", "");
        ShopDSA.LinearSearchResult r = ShopDSA.linearSearch(store.products, store.productCount, q);
        StringBuilder sb = new StringBuilder("{\"checkedCount\":" + r.checkedCount + ",\"matches\":[");
        for (int i = 0; i < r.matches.size(); i++) {
            if (i > 0) sb.append(",");
            sb.append(JsonUtil.q(r.matches.get(i).name));
        }
        sendJson(ex, 200, sb.append("]}").toString());
    }

    private static void dsaBinary(HttpExchange ex) throws IOException {
        int id = Integer.parseInt(queryParams(ex).getOrDefault("id", "0"));
        ShopDSA.BinarySearchResult r = ShopDSA.binarySearchById(store.products, store.productCount, id);
        StringBuilder steps = new StringBuilder("[");
        for (int i = 0; i < r.steps.size(); i++) {
            ShopDSA.BinaryStep st = r.steps.get(i);
            if (i > 0) steps.append(",");
            steps.append("{\"step\":").append(st.step).append(",\"low\":").append(st.low)
                 .append(",\"mid\":").append(st.mid).append(",\"high\":").append(st.high)
                 .append(",\"note\":").append(JsonUtil.q(st.note)).append("}");
        }
        sendJson(ex, 200, "{\"found\":" + JsonUtil.q(r.found == null ? "Not found" : r.found.name)
                + ",\"sortedIndex\":" + r.sortedIndex + ",\"steps\":" + steps.append("]") + "}");
    }

    private static void dsaSort(HttpExchange ex) throws IOException {
        Map<String, String> q = queryParams(ex);
        String algo = q.getOrDefault("algorithm", "bubble");
        String by = q.getOrDefault("by", "price");
        boolean desc = "desc".equalsIgnoreCase(q.getOrDefault("order", "asc"));
        ShopDSA.SortResult r = ShopDSA.sort(store.products, store.productCount, algo, by, desc);
        StringBuilder top = new StringBuilder("[");
        for (int i = 0; i < Math.min(5, r.items.length); i++) {
            if (i > 0) top.append(",");
            top.append("{\"name\":").append(JsonUtil.q(r.items[i].name)).append(",\"price\":").append(r.items[i].price).append("}");
        }
        sendJson(ex, 200, "{\"algorithm\":" + JsonUtil.q(r.algorithm) + ",\"comparisons\":" + r.comparisons
                + ",\"swapsOrShifts\":" + r.swapsOrShifts + ",\"preview\":" + top.append("]") + "}");
    }

    private static void dsaHashMap(HttpExchange ex) throws IOException {
        int id = Integer.parseInt(queryParams(ex).getOrDefault("id", "0"));
        Models.Product p = store.index.get(id);
        sendJson(ex, 200, "{\"containsKey\":" + store.index.containsKey(id)
                + ",\"name\":" + JsonUtil.q(p == null ? "null" : p.name) + "}");
    }

    private static void dsaHashSet(HttpExchange ex) throws IOException {
        String sku = queryParams(ex).getOrDefault("sku", "");
        sendJson(ex, 200, "{\"sku\":" + JsonUtil.q(sku) + ",\"exists\":" + store.index.containsSku(sku)
                + ",\"size\":" + store.index.skuCount() + "}");
    }

    // ---------- HELPERS ----------
    private static String adminName(int id) {
        for (Models.Admin a : store.admins) if (a.id == id) return a.name;
        return "Admin";
    }

    private static String stringListJson(List<String> list) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < list.size(); i++) {
            if (i > 0) sb.append(",");
            sb.append(JsonUtil.q(list.get(i)));
        }
        return sb.append("]").toString();
    }

    private static String errorJson(String msg) {
        return "{\"error\":" + JsonUtil.q(msg) + "}";
    }

    private static Map<String, Object> readJson(HttpExchange ex) throws IOException {
        String body = new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        return JsonUtil.asObj(JsonUtil.parse(body));
    }

    private static Map<String, String> queryParams(HttpExchange ex) {
        Map<String, String> map = new HashMap<>();
        String q = ex.getRequestURI().getRawQuery();
        if (q == null || q.isEmpty()) return map;
        for (String pair : q.split("&")) {
            String[] parts = pair.split("=", 2);
            map.put(URLDecoder.decode(parts[0], StandardCharsets.UTF_8),
                    parts.length > 1 ? URLDecoder.decode(parts[1], StandardCharsets.UTF_8) : "");
        }
        return map;
    }

    private static void sendJson(HttpExchange ex, int status, String json) throws IOException {
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", "application/json; charset=UTF-8");
        ex.sendResponseHeaders(status, bytes.length);
        try (OutputStream os = ex.getResponseBody()) { os.write(bytes); }
    }

    private static void serveUpload(HttpExchange ex, String name) throws IOException {
        Path file = JsonUtil.UPLOAD_DIR.resolve(Paths.get(name).getFileName().toString()).normalize();
        if (!file.startsWith(JsonUtil.UPLOAD_DIR) || !Files.exists(file)) {
            sendJson(ex, 404, errorJson("File not found.")); return;
        }
        byte[] bytes = Files.readAllBytes(file);
        ex.sendResponseHeaders(200, bytes.length);
        try (OutputStream os = ex.getResponseBody()) { os.write(bytes); }
    }

    private static void serveFrontend(HttpExchange ex, String reqPath) throws IOException {
        String rel = "/".equals(reqPath) ? "index.html" : reqPath.substring(1);
        Path file = FRONTEND.resolve(rel).normalize();
        if (!file.startsWith(FRONTEND) || !Files.exists(file) || Files.isDirectory(file)) {
            file = FRONTEND.resolve("index.html");
        }
        String type = rel.endsWith(".css") ? "text/css; charset=UTF-8"
                : rel.endsWith(".js") ? "application/javascript; charset=UTF-8"
                : "text/html; charset=UTF-8";
        byte[] bytes = Files.readAllBytes(file);
        ex.getResponseHeaders().set("Content-Type", type);
        ex.sendResponseHeaders(200, bytes.length);
        try (OutputStream os = ex.getResponseBody()) { os.write(bytes); }
    }
}
