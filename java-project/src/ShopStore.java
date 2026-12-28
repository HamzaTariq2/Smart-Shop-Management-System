import java.io.IOException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;

/**
 * Persistent JSON File I/O Store holding all 11 shop data files inside ./data/.
 * Also owns the live DSA instances: Product[] array, UndoStack (LIFO),
 * OrderQueue (FIFO), and ProductIndex (HashMap + HashSet).
 */
public class ShopStore {

    public final Models.Product[] products = new Models.Product[500];
    public int productCount = 0;

    public final List<Models.Admin> admins = new ArrayList<>();
    public final List<Models.Customer> customers = new ArrayList<>();
    public final List<Models.Category> categories = new ArrayList<>();
    public final List<Models.Supplier> suppliers = new ArrayList<>();
    public final List<Models.InventoryHistory> inventoryHistory = new ArrayList<>();
    public final List<Models.Order> orders = new ArrayList<>();
    public final List<Models.OrderHistory> orderHistory = new ArrayList<>();
    public final List<Models.Payment> payments = new ArrayList<>();
    public final List<Models.Sale> sales = new ArrayList<>();
    public final List<Models.Notification> notifications = new ArrayList<>();

    public final ShopDSA.UndoStack undoStack = new ShopDSA.UndoStack(50);
    public final ShopDSA.OrderQueue orderQueue = new ShopDSA.OrderQueue(500);
    public final ShopDSA.ProductIndex index = new ShopDSA.ProductIndex();

    public ShopStore() throws IOException {
        loadAll();
        seedIfEmpty();
        rebuildStructures();
        refreshAlerts();
    }

    public static String nowIso() {
        return Instant.now().toString();
    }

    public static double round2(double v) {
        return Math.round(v * 100.0) / 100.0;
    }

    public int nextProductId() {
        int max = 0;
        for (int i = 0; i < productCount; i++) {
            if (products[i].id > max) max = products[i].id;
        }
        return max + 1;
    }

    public int nextInvoiceNo() {
        int max = 1000;
        for (Models.Sale s : sales) {
            if (s.invoiceNo > max) max = s.invoiceNo;
        }
        return max + 1;
    }

    public int findProductArrayIndex(int id) {
        for (int i = 0; i < productCount; i++) {
            if (products[i].id == id) return i;
        }
        return -1;
    }

    public void deleteProductAt(int idx) {
        for (int i = idx; i < productCount - 1; i++) {
            products[i] = products[i + 1];
        }
        products[--productCount] = null;
    }

    public void rebuildStructures() {
        index.rebuild(products, productCount);
        for (Models.Order o : orders) {
            if ("Pending".equals(o.status) || "Confirmed".equals(o.status)) {
                orderQueue.enqueue(o.orderRef);
            }
        }
    }

    public boolean isExpired(Models.Product p) {
        if (p.expiryDate == null || p.expiryDate.isEmpty()) return false;
        return p.expiryDate.compareTo(LocalDate.now().toString()) < 0;
    }

    public boolean isExpiringSoon(Models.Product p) {
        if (p.expiryDate == null || p.expiryDate.isEmpty() || isExpired(p)) return false;
        try {
            long days = ChronoUnit.DAYS.between(LocalDate.now(), LocalDate.parse(p.expiryDate));
            return days >= 0 && days <= 14;
        } catch (Exception e) {
            return false;
        }
    }

    public boolean isLowStock(Models.Product p) {
        return p.quantity > 0 && p.quantity <= p.lowStockThreshold;
    }

    public void addNotification(String type, String title, String message) {
        int id = notifications.isEmpty() ? 1 : notifications.get(notifications.size() - 1).id + 1;
        // Avoid repeating identical unread alert title
        for (int i = notifications.size() - 1; i >= Math.max(0, notifications.size() - 25); i--) {
            Models.Notification n = notifications.get(i);
            if (n.type.equals(type) && n.title.equals(title) && !n.read) return;
        }
        notifications.add(new Models.Notification(id, type, title, message, false, nowIso()));
        if (notifications.size() > 200) notifications.remove(0);
        saveNotifications();
    }

    public void logInventory(Models.Product p, int change, int prevQty, String reason, String actor) {
        int id = inventoryHistory.isEmpty() ? 1 : inventoryHistory.get(inventoryHistory.size() - 1).id + 1;
        inventoryHistory.add(new Models.InventoryHistory(
                id, p.id, p.name, p.sku, change, prevQty, p.quantity, reason, actor, nowIso()
        ));
        saveInventoryHistory();
    }

    public void refreshAlerts() {
        for (int i = 0; i < productCount; i++) {
            Models.Product p = products[i];
            if (isExpired(p)) {
                addNotification("expired", "Expired: " + p.name, "Batch " + p.batchNo + " expired on " + p.expiryDate + ".");
            } else if (isExpiringSoon(p)) {
                addNotification("expiring", "Expiring soon: " + p.name, "Batch " + p.batchNo + " expires on " + p.expiryDate + ".");
            }
            if (p.quantity == 0) {
                addNotification("out_of_stock", "Out of stock: " + p.name, "SKU " + p.sku + " has 0 units.");
            } else if (isLowStock(p)) {
                addNotification("low_stock", "Low stock: " + p.name, p.quantity + " units left (min " + p.lowStockThreshold + ").");
            }
        }
    }

    // ---------- LOAD ALL 11 JSON FILES ----------
    private void loadAll() throws IOException {
        for (Object o : JsonUtil.asList(JsonUtil.parse(JsonUtil.readFile("admins.json", "[]")))) {
            Map<String, Object> m = JsonUtil.asObj(o);
            admins.add(new Models.Admin(
                    JsonUtil.numInt(m, "id", 1), JsonUtil.str(m, "name", ""),
                    JsonUtil.str(m, "email", ""), JsonUtil.str(m, "passwordHash", ""),
                    JsonUtil.str(m, "createdAt", nowIso())
            ));
        }
        for (Object o : JsonUtil.asList(JsonUtil.parse(JsonUtil.readFile("customers.json", "[]")))) {
            Map<String, Object> m = JsonUtil.asObj(o);
            Models.Customer c = new Models.Customer(
                    JsonUtil.numInt(m, "id", 1), JsonUtil.str(m, "name", ""),
                    JsonUtil.str(m, "email", ""), JsonUtil.str(m, "passwordHash", ""),
                    JsonUtil.str(m, "phone", ""), JsonUtil.str(m, "createdAt", nowIso())
            );
            for (Object ao : JsonUtil.asList(m.get("addresses"))) {
                Map<String, Object> am = JsonUtil.asObj(ao);
                c.addresses.add(new Models.SavedAddress(
                        JsonUtil.str(am, "id", ""), JsonUtil.str(am, "label", "Home"),
                        JsonUtil.str(am, "street", ""), JsonUtil.str(am, "city", ""),
                        JsonUtil.str(am, "postalCode", ""), JsonUtil.str(am, "phone", "")
                ));
            }
            customers.add(c);
        }
        for (Object o : JsonUtil.asList(JsonUtil.parse(JsonUtil.readFile("categories.json", "[]")))) {
            Map<String, Object> m = JsonUtil.asObj(o);
            categories.add(new Models.Category(
                    JsonUtil.numInt(m, "id", 1), JsonUtil.str(m, "name", ""),
                    JsonUtil.str(m, "description", "")
            ));
        }
        for (Object o : JsonUtil.asList(JsonUtil.parse(JsonUtil.readFile("suppliers.json", "[]")))) {
            Map<String, Object> m = JsonUtil.asObj(o);
            suppliers.add(new Models.Supplier(
                    JsonUtil.numInt(m, "id", 1), JsonUtil.str(m, "name", ""),
                    JsonUtil.str(m, "contact", ""), JsonUtil.str(m, "email", ""),
                    JsonUtil.str(m, "address", "")
            ));
        }
        for (Object o : JsonUtil.asList(JsonUtil.parse(JsonUtil.readFile("products.json", "[]")))) {
            if (productCount >= products.length) break;
            Map<String, Object> m = JsonUtil.asObj(o);
            products[productCount++] = new Models.Product(
                    JsonUtil.numInt(m, "id", productCount + 1),
                    JsonUtil.str(m, "sku", ""),
                    JsonUtil.str(m, "name", ""),
                    JsonUtil.str(m, "category", "General"),
                    JsonUtil.str(m, "description", ""),
                    JsonUtil.numDbl(m, "purchasePrice", 0),
                    JsonUtil.numDbl(m, "price", 0),
                    JsonUtil.numInt(m, "quantity", 0),
                    JsonUtil.numInt(m, "lowStockThreshold", 5),
                    JsonUtil.numInt(m, "supplierId", 0),
                    JsonUtil.str(m, "supplierName", "Direct"),
                    JsonUtil.str(m, "batchNo", "B-01"),
                    JsonUtil.str(m, "mfgDate", ""),
                    JsonUtil.str(m, "expiryDate", ""),
                    JsonUtil.str(m, "imageUrl", ""),
                    JsonUtil.str(m, "createdAt", nowIso()),
                    JsonUtil.str(m, "updatedAt", nowIso())
            );
        }
        for (Object o : JsonUtil.asList(JsonUtil.parse(JsonUtil.readFile("inventory_history.json", "[]")))) {
            Map<String, Object> m = JsonUtil.asObj(o);
            inventoryHistory.add(new Models.InventoryHistory(
                    JsonUtil.numInt(m, "id", 1), JsonUtil.numInt(m, "productId", 0),
                    JsonUtil.str(m, "productName", ""), JsonUtil.str(m, "sku", ""),
                    JsonUtil.numInt(m, "change", 0), JsonUtil.numInt(m, "previousQty", 0),
                    JsonUtil.numInt(m, "newQty", 0), JsonUtil.str(m, "reason", ""),
                    JsonUtil.str(m, "actor", ""), JsonUtil.str(m, "createdAt", nowIso())
            ));
        }
        for (Object o : JsonUtil.asList(JsonUtil.parse(JsonUtil.readFile("orders.json", "[]")))) {
            Map<String, Object> m = JsonUtil.asObj(o);
            Models.Order ord = new Models.Order();
            ord.id = JsonUtil.numInt(m, "id", 1);
            ord.orderRef = JsonUtil.str(m, "orderRef", "");
            ord.trackingToken = JsonUtil.str(m, "trackingToken", "");
            ord.customerId = JsonUtil.numInt(m, "customerId", 0);
            ord.customerName = JsonUtil.str(m, "customerName", "");
            ord.customerEmail = JsonUtil.str(m, "customerEmail", "");
            ord.customerPhone = JsonUtil.str(m, "customerPhone", "");
            ord.shippingAddress = JsonUtil.str(m, "shippingAddress", "");
            ord.isGuest = JsonUtil.bool(m, "isGuest", true);
            ord.subtotal = JsonUtil.numDbl(m, "subtotal", 0);
            ord.tax = JsonUtil.numDbl(m, "tax", 0);
            ord.discount = JsonUtil.numDbl(m, "discount", 0);
            ord.total = JsonUtil.numDbl(m, "total", 0);
            ord.paymentMethod = JsonUtil.str(m, "paymentMethod", "Cash on Delivery");
            ord.status = JsonUtil.str(m, "status", "Pending");
            ord.stockDeducted = JsonUtil.bool(m, "stockDeducted", true);
            ord.stockRestored = JsonUtil.bool(m, "stockRestored", false);
            ord.createdAt = JsonUtil.str(m, "createdAt", nowIso());
            ord.updatedAt = JsonUtil.str(m, "updatedAt", nowIso());
            for (Object io : JsonUtil.asList(m.get("items"))) {
                Map<String, Object> im = JsonUtil.asObj(io);
                ord.items.add(new Models.OrderItem(
                        JsonUtil.numInt(im, "productId", 0), JsonUtil.str(im, "sku", ""),
                        JsonUtil.str(im, "name", ""), JsonUtil.numDbl(im, "unitPrice", 0),
                        JsonUtil.numInt(im, "quantity", 0), JsonUtil.numDbl(im, "lineTotal", 0)
                ));
            }
            for (Object to : JsonUtil.asList(m.get("timeline"))) {
                Map<String, Object> tm = JsonUtil.asObj(to);
                ord.timeline.add(new Models.TimelineEvent(
                        JsonUtil.str(tm, "status", "Pending"), JsonUtil.str(tm, "note", ""),
                        JsonUtil.str(tm, "timestamp", nowIso())
                ));
            }
            orders.add(ord);
        }
        for (Object o : JsonUtil.asList(JsonUtil.parse(JsonUtil.readFile("order_history.json", "[]")))) {
            Map<String, Object> m = JsonUtil.asObj(o);
            orderHistory.add(new Models.OrderHistory(
                    JsonUtil.numInt(m, "id", 1), JsonUtil.numInt(m, "orderId", 0),
                    JsonUtil.str(m, "orderRef", ""), JsonUtil.str(m, "fromStatus", ""),
                    JsonUtil.str(m, "toStatus", ""), JsonUtil.str(m, "note", ""),
                    JsonUtil.str(m, "actor", ""), JsonUtil.str(m, "timestamp", nowIso())
            ));
        }
        for (Object o : JsonUtil.asList(JsonUtil.parse(JsonUtil.readFile("payments.json", "[]")))) {
            Map<String, Object> m = JsonUtil.asObj(o);
            payments.add(new Models.Payment(
                    JsonUtil.numInt(m, "id", 1), JsonUtil.str(m, "source", "online"),
                    JsonUtil.str(m, "reference", ""), JsonUtil.str(m, "method", "Cash"),
                    JsonUtil.numDbl(m, "amount", 0), JsonUtil.str(m, "status", "Paid"),
                    JsonUtil.str(m, "timestamp", nowIso())
            ));
        }
        for (Object o : JsonUtil.asList(JsonUtil.parse(JsonUtil.readFile("sales.json", "[]")))) {
            Map<String, Object> m = JsonUtil.asObj(o);
            Models.Sale s = new Models.Sale();
            s.id = JsonUtil.numInt(m, "id", 1);
            s.invoiceNo = JsonUtil.numInt(m, "invoiceNo", 1001);
            s.source = JsonUtil.str(m, "source", "pos");
            s.orderRef = JsonUtil.str(m, "orderRef", "");
            s.subtotal = JsonUtil.numDbl(m, "subtotal", 0);
            s.discount = JsonUtil.numDbl(m, "discount", 0);
            s.tax = JsonUtil.numDbl(m, "tax", 0);
            s.total = JsonUtil.numDbl(m, "total", 0);
            s.paymentMethod = JsonUtil.str(m, "paymentMethod", "Cash");
            s.customerName = JsonUtil.str(m, "customerName", "Walk-in Customer");
            s.dateTime = JsonUtil.str(m, "dateTime", nowIso());
            for (Object io : JsonUtil.asList(m.get("items"))) {
                Map<String, Object> im = JsonUtil.asObj(io);
                s.items.add(new Models.OrderItem(
                        JsonUtil.numInt(im, "productId", 0), JsonUtil.str(im, "sku", ""),
                        JsonUtil.str(im, "name", ""), JsonUtil.numDbl(im, "unitPrice", 0),
                        JsonUtil.numInt(im, "quantity", 0), JsonUtil.numDbl(im, "lineTotal", 0)
                ));
            }
            sales.add(s);
        }
        for (Object o : JsonUtil.asList(JsonUtil.parse(JsonUtil.readFile("notifications.json", "[]")))) {
            Map<String, Object> m = JsonUtil.asObj(o);
            notifications.add(new Models.Notification(
                    JsonUtil.numInt(m, "id", 1), JsonUtil.str(m, "type", "sale"),
                    JsonUtil.str(m, "title", ""), JsonUtil.str(m, "message", ""),
                    JsonUtil.bool(m, "read", false), JsonUtil.str(m, "createdAt", nowIso())
            ));
        }
    }

    // ---------- SAVE HELPERS ----------
    private void safeWrite(String file, String json) {
        try { JsonUtil.writeFile(file, json); }
        catch (IOException e) { throw new RuntimeException("Failed saving " + file, e); }
    }

    public void saveAdmins() {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < admins.size(); i++) {
            Models.Admin a = admins.get(i);
            if (i > 0) sb.append(",");
            sb.append("{\"id\":").append(a.id)
              .append(",\"name\":").append(JsonUtil.q(a.name))
              .append(",\"email\":").append(JsonUtil.q(a.email))
              .append(",\"passwordHash\":").append(JsonUtil.q(a.passwordHash))
              .append(",\"createdAt\":").append(JsonUtil.q(a.createdAt)).append("}");
        }
        safeWrite("admins.json", sb.append("]").toString());
    }

    public void saveCustomers() {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < customers.size(); i++) {
            Models.Customer c = customers.get(i);
            if (i > 0) sb.append(",");
            sb.append("{\"id\":").append(c.id)
              .append(",\"name\":").append(JsonUtil.q(c.name))
              .append(",\"email\":").append(JsonUtil.q(c.email))
              .append(",\"passwordHash\":").append(JsonUtil.q(c.passwordHash))
              .append(",\"phone\":").append(JsonUtil.q(c.phone))
              .append(",\"addresses\":").append(addressesJson(c.addresses))
              .append(",\"createdAt\":").append(JsonUtil.q(c.createdAt)).append("}");
        }
        safeWrite("customers.json", sb.append("]").toString());
    }

    public void saveCategories() {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < categories.size(); i++) {
            Models.Category c = categories.get(i);
            if (i > 0) sb.append(",");
            sb.append("{\"id\":").append(c.id)
              .append(",\"name\":").append(JsonUtil.q(c.name))
              .append(",\"description\":").append(JsonUtil.q(c.description)).append("}");
        }
        safeWrite("categories.json", sb.append("]").toString());
    }

    public void saveSuppliers() {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < suppliers.size(); i++) {
            Models.Supplier s = suppliers.get(i);
            if (i > 0) sb.append(",");
            sb.append("{\"id\":").append(s.id)
              .append(",\"name\":").append(JsonUtil.q(s.name))
              .append(",\"contact\":").append(JsonUtil.q(s.contact))
              .append(",\"email\":").append(JsonUtil.q(s.email))
              .append(",\"address\":").append(JsonUtil.q(s.address)).append("}");
        }
        safeWrite("suppliers.json", sb.append("]").toString());
    }

    public void saveProducts() {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < productCount; i++) {
            if (i > 0) sb.append(",");
            sb.append(productJson(products[i]));
        }
        safeWrite("products.json", sb.append("]").toString());
        index.rebuild(products, productCount);
    }

    public void saveInventoryHistory() {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < inventoryHistory.size(); i++) {
            Models.InventoryHistory h = inventoryHistory.get(i);
            if (i > 0) sb.append(",");
            sb.append("{\"id\":").append(h.id)
              .append(",\"productId\":").append(h.productId)
              .append(",\"productName\":").append(JsonUtil.q(h.productName))
              .append(",\"sku\":").append(JsonUtil.q(h.sku))
              .append(",\"change\":").append(h.change)
              .append(",\"previousQty\":").append(h.previousQty)
              .append(",\"newQty\":").append(h.newQty)
              .append(",\"reason\":").append(JsonUtil.q(h.reason))
              .append(",\"actor\":").append(JsonUtil.q(h.actor))
              .append(",\"createdAt\":").append(JsonUtil.q(h.createdAt)).append("}");
        }
        safeWrite("inventory_history.json", sb.append("]").toString());
    }

    public void saveOrders() {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < orders.size(); i++) {
            if (i > 0) sb.append(",");
            sb.append(orderJson(orders.get(i), true));
        }
        safeWrite("orders.json", sb.append("]").toString());
    }

    public void saveOrderHistory() {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < orderHistory.size(); i++) {
            Models.OrderHistory h = orderHistory.get(i);
            if (i > 0) sb.append(",");
            sb.append("{\"id\":").append(h.id)
              .append(",\"orderId\":").append(h.orderId)
              .append(",\"orderRef\":").append(JsonUtil.q(h.orderRef))
              .append(",\"fromStatus\":").append(JsonUtil.q(h.fromStatus))
              .append(",\"toStatus\":").append(JsonUtil.q(h.toStatus))
              .append(",\"note\":").append(JsonUtil.q(h.note))
              .append(",\"actor\":").append(JsonUtil.q(h.actor))
              .append(",\"timestamp\":").append(JsonUtil.q(h.timestamp)).append("}");
        }
        safeWrite("order_history.json", sb.append("]").toString());
    }

    public void savePayments() {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < payments.size(); i++) {
            Models.Payment p = payments.get(i);
            if (i > 0) sb.append(",");
            sb.append("{\"id\":").append(p.id)
              .append(",\"source\":").append(JsonUtil.q(p.source))
              .append(",\"reference\":").append(JsonUtil.q(p.reference))
              .append(",\"method\":").append(JsonUtil.q(p.method))
              .append(",\"amount\":").append(p.amount)
              .append(",\"status\":").append(JsonUtil.q(p.status))
              .append(",\"timestamp\":").append(JsonUtil.q(p.timestamp)).append("}");
        }
        safeWrite("payments.json", sb.append("]").toString());
    }

    public void saveSales() {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < sales.size(); i++) {
            if (i > 0) sb.append(",");
            sb.append(saleJson(sales.get(i)));
        }
        safeWrite("sales.json", sb.append("]").toString());
    }

    public void saveNotifications() {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < notifications.size(); i++) {
            Models.Notification n = notifications.get(i);
            if (i > 0) sb.append(",");
            sb.append("{\"id\":").append(n.id)
              .append(",\"type\":").append(JsonUtil.q(n.type))
              .append(",\"title\":").append(JsonUtil.q(n.title))
              .append(",\"message\":").append(JsonUtil.q(n.message))
              .append(",\"read\":").append(n.read)
              .append(",\"createdAt\":").append(JsonUtil.q(n.createdAt)).append("}");
        }
        safeWrite("notifications.json", sb.append("]").toString());
    }

    // ---------- JSON SERIALIZERS ----------
    public String addressesJson(List<Models.SavedAddress> list) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < list.size(); i++) {
            Models.SavedAddress a = list.get(i);
            if (i > 0) sb.append(",");
            sb.append("{\"id\":").append(JsonUtil.q(a.id))
              .append(",\"label\":").append(JsonUtil.q(a.label))
              .append(",\"street\":").append(JsonUtil.q(a.street))
              .append(",\"city\":").append(JsonUtil.q(a.city))
              .append(",\"postalCode\":").append(JsonUtil.q(a.postalCode))
              .append(",\"phone\":").append(JsonUtil.q(a.phone)).append("}");
        }
        return sb.append("]").toString();
    }

    public String productJson(Models.Product p) {
        boolean exp = isExpired(p), soon = isExpiringSoon(p), low = isLowStock(p);
        return "{\"id\":" + p.id
                + ",\"sku\":" + JsonUtil.q(p.sku)
                + ",\"name\":" + JsonUtil.q(p.name)
                + ",\"category\":" + JsonUtil.q(p.category)
                + ",\"description\":" + JsonUtil.q(p.description)
                + ",\"purchasePrice\":" + p.purchasePrice
                + ",\"price\":" + p.price
                + ",\"quantity\":" + p.quantity
                + ",\"lowStockThreshold\":" + p.lowStockThreshold
                + ",\"supplierId\":" + p.supplierId
                + ",\"supplierName\":" + JsonUtil.q(p.supplierName)
                + ",\"batchNo\":" + JsonUtil.q(p.batchNo)
                + ",\"mfgDate\":" + JsonUtil.q(p.mfgDate)
                + ",\"expiryDate\":" + JsonUtil.q(p.expiryDate)
                + ",\"imageUrl\":" + JsonUtil.q(p.imageUrl)
                + ",\"isExpired\":" + exp
                + ",\"isExpiringSoon\":" + soon
                + ",\"isLowStock\":" + low
                + ",\"sellable\":" + (!exp && p.quantity > 0)
                + ",\"createdAt\":" + JsonUtil.q(p.createdAt)
                + ",\"updatedAt\":" + JsonUtil.q(p.updatedAt) + "}";
    }

    public String itemsJson(List<Models.OrderItem> items) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < items.size(); i++) {
            Models.OrderItem it = items.get(i);
            if (i > 0) sb.append(",");
            sb.append("{\"productId\":").append(it.productId)
              .append(",\"sku\":").append(JsonUtil.q(it.sku))
              .append(",\"name\":").append(JsonUtil.q(it.name))
              .append(",\"unitPrice\":").append(it.unitPrice)
              .append(",\"quantity\":").append(it.quantity)
              .append(",\"lineTotal\":").append(it.lineTotal).append("}");
        }
        return sb.append("]").toString();
    }

    public String orderJson(Models.Order o, boolean includeToken) {
        StringBuilder tl = new StringBuilder("[");
        for (int i = 0; i < o.timeline.size(); i++) {
            Models.TimelineEvent ev = o.timeline.get(i);
            if (i > 0) tl.append(",");
            tl.append("{\"status\":").append(JsonUtil.q(ev.status))
              .append(",\"note\":").append(JsonUtil.q(ev.note))
              .append(",\"timestamp\":").append(JsonUtil.q(ev.timestamp)).append("}");
        }
        tl.append("]");

        return "{\"id\":" + o.id
                + ",\"orderRef\":" + JsonUtil.q(o.orderRef)
                + (includeToken ? ",\"trackingToken\":" + JsonUtil.q(o.trackingToken) : "")
                + ",\"customerId\":" + o.customerId
                + ",\"customerName\":" + JsonUtil.q(o.customerName)
                + ",\"customerEmail\":" + JsonUtil.q(o.customerEmail)
                + ",\"customerPhone\":" + JsonUtil.q(o.customerPhone)
                + ",\"shippingAddress\":" + JsonUtil.q(o.shippingAddress)
                + ",\"isGuest\":" + o.isGuest
                + ",\"items\":" + itemsJson(o.items)
                + ",\"subtotal\":" + o.subtotal
                + ",\"tax\":" + o.tax
                + ",\"discount\":" + o.discount
                + ",\"total\":" + o.total
                + ",\"paymentMethod\":" + JsonUtil.q(o.paymentMethod)
                + ",\"status\":" + JsonUtil.q(o.status)
                + ",\"stockDeducted\":" + o.stockDeducted
                + ",\"stockRestored\":" + o.stockRestored
                + ",\"timeline\":" + tl
                + ",\"createdAt\":" + JsonUtil.q(o.createdAt)
                + ",\"updatedAt\":" + JsonUtil.q(o.updatedAt) + "}";
    }

    public String saleJson(Models.Sale s) {
        return "{\"id\":" + s.id
                + ",\"invoiceNo\":" + s.invoiceNo
                + ",\"source\":" + JsonUtil.q(s.source)
                + ",\"orderRef\":" + JsonUtil.q(s.orderRef)
                + ",\"items\":" + itemsJson(s.items)
                + ",\"subtotal\":" + s.subtotal
                + ",\"discount\":" + s.discount
                + ",\"tax\":" + s.tax
                + ",\"total\":" + s.total
                + ",\"paymentMethod\":" + JsonUtil.q(s.paymentMethod)
                + ",\"customerName\":" + JsonUtil.q(s.customerName)
                + ",\"dateTime\":" + JsonUtil.q(s.dateTime) + "}";
    }

    // ---------- INITIAL SEED ----------
    private void seedIfEmpty() {
        if (categories.isEmpty()) {
            categories.add(new Models.Category(1, "Dairy & Eggs", "Fresh milk, butter, eggs, and yogurt"));
            categories.add(new Models.Category(2, "Bakery", "Daily baked bread and loaves"));
            categories.add(new Models.Category(3, "Pantry Staples", "Rice, flour, oil, and everyday grains"));
            categories.add(new Models.Category(4, "Beverages", "Juices and mineral water"));
            categories.add(new Models.Category(5, "Coffee & Tea", "Roasted coffee and green tea"));
            categories.add(new Models.Category(6, "Household", "Home care and dish essentials"));
            saveCategories();
        }
        if (suppliers.isEmpty()) {
            suppliers.add(new Models.Supplier(1, "Valley Fresh Dairy", "+92 300 4112201", "orders@valleyfresh.example", "Canal Road, Lahore"));
            suppliers.add(new Models.Supplier(2, "Hearthstone Mills", "+92 321 5509123", "supply@hearthstone.example", "Industrial Area B, Faisalabad"));
            suppliers.add(new Models.Supplier(3, "Orchard Gate Foods", "+92 333 7788010", "sales@orchardgate.example", "Sector I-9, Islamabad"));
            saveSuppliers();
        }
        if (productCount == 0) {
            String now = nowIso();
            LocalDate today = LocalDate.now();
            addSeed(1, "DRY-1001", "Milk (1L)", "Dairy & Eggs", "Fresh organic whole milk.", 145, 210, 28, 8, 1, "Valley Fresh Dairy", "MLK-26A", today.minusDays(2).toString(), today.plusDays(9).toString(), now);
            addSeed(2, "BKR-1002", "Bread (Sourdough)", "Bakery", "Artisan sourdough loaf baked daily.", 180, 320, 14, 6, 2, "Hearthstone Mills", "SRD-41B", today.minusDays(1).toString(), today.plusDays(4).toString(), now);
            addSeed(3, "DRY-1003", "Eggs (12 pcs)", "Dairy & Eggs", "Farm-fresh free-range brown eggs.", 290, 420, 4, 10, 1, "Valley Fresh Dairy", "EGG-53F", today.minusDays(3).toString(), today.plusDays(18).toString(), now);
            addSeed(4, "PNT-1004", "Basmati Rice (5kg)", "Pantry Staples", "Aged long-grain basmati rice.", 1450, 1890, 22, 6, 2, "Hearthstone Mills", "RCE-88C", today.minusDays(30).toString(), today.plusDays(300).toString(), now);
            addSeed(5, "BEV-1005", "Orange Juice (750ml)", "Beverages", "Cold-pressed natural orange juice.", 220, 360, 5, 8, 3, "Orchard Gate Foods", "OJC-12D", today.minusDays(3).toString(), today.plusDays(6).toString(), now);
            addSeed(6, "PNT-1006", "Olive Oil (500ml)", "Pantry Staples", "Extra virgin cold-pressed olive oil.", 1280, 1750, 19, 5, 3, "Orchard Gate Foods", "OLV-21G", today.minusDays(40).toString(), today.plusDays(360).toString(), now);
            addSeed(7, "CFE-1007", "Coffee & Tea Set", "Coffee & Tea", "Arabica roast beans and green tea.", 820, 1290, 16, 5, 3, "Orchard Gate Foods", "CFT-09E", today.minusDays(15).toString(), today.plusDays(240).toString(), now);
            addSeed(8, "DRY-1008", "Plain Yogurt (500g)", "Dairy & Eggs", "Expired sample batch blocked from sale.", 190, 295, 7, 5, 1, "Valley Fresh Dairy", "YGT-04Z", today.minusDays(18).toString(), today.minusDays(2).toString(), now);
            addSeed(9, "DRY-1009", "Salted Butter (250g)", "Dairy & Eggs", "Cultured dairy butter (out of stock).", 410, 580, 0, 6, 1, "Valley Fresh Dairy", "BTR-19K", today.minusDays(10).toString(), today.plusDays(30).toString(), now);
            addSeed(10, "HSH-1010", "Dishwashing Liquid (1L)", "Household", "Plant-derived lemon dish liquid.", 310, 490, 35, 10, 3, "Orchard Gate Foods", "DSH-74H", today.minusDays(20).toString(), today.plusDays(400).toString(), now);
            saveProducts();
        }
    }

    private void addSeed(int id, String sku, String name, String cat, String desc,
                         double buy, double sell, int qty, int min, int supId,
                         String supName, String batch, String mfg, String exp, String now) {
        products[productCount++] = new Models.Product(
                id, sku, name, cat, desc, buy, sell, qty, min, supId, supName, batch, mfg, exp, "", now, now
        );
    }
}
