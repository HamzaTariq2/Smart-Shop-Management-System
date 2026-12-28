import java.util.ArrayList;
import java.util.List;

// Beginner-friendly OOP models for Smart Shop Management System
public class Models {

    public static class Admin {
        public int id;
        public String name;
        public String email;
        public String passwordHash;
        public String createdAt;

        public Admin(int id, String name, String email, String passwordHash, String createdAt) {
            this.id = id;
            this.name = name;
            this.email = email;
            this.passwordHash = passwordHash;
            this.createdAt = createdAt;
        }
    }

    public static class SavedAddress {
        public String id;
        public String label;
        public String street;
        public String city;
        public String postalCode;
        public String phone;

        public SavedAddress(String id, String label, String street, String city, String postalCode, String phone) {
            this.id = id;
            this.label = label;
            this.street = street;
            this.city = city;
            this.postalCode = postalCode;
            this.phone = phone;
        }
    }

    public static class Customer {
        public int id;
        public String name;
        public String email;
        public String passwordHash;
        public String phone;
        public List<SavedAddress> addresses = new ArrayList<>();
        public String createdAt;

        public Customer(int id, String name, String email, String passwordHash, String phone, String createdAt) {
            this.id = id;
            this.name = name;
            this.email = email;
            this.passwordHash = passwordHash;
            this.phone = phone;
            this.createdAt = createdAt;
        }
    }

    public static class Category {
        public int id;
        public String name;
        public String description;

        public Category(int id, String name, String description) {
            this.id = id;
            this.name = name;
            this.description = description;
        }
    }

    public static class Supplier {
        public int id;
        public String name;
        public String contact;
        public String email;
        public String address;

        public Supplier(int id, String name, String contact, String email, String address) {
            this.id = id;
            this.name = name;
            this.contact = contact;
            this.email = email;
            this.address = address;
        }
    }

    public static class Product {
        public int id;
        public String sku;
        public String name;
        public String category;
        public String description;
        public double purchasePrice;
        public double price;
        public int quantity;
        public int lowStockThreshold;
        public int supplierId;
        public String supplierName;
        public String batchNo;
        public String mfgDate;
        public String expiryDate;
        public String imageUrl;
        public String createdAt;
        public String updatedAt;

        public Product(int id, String sku, String name, String category, String description,
                       double purchasePrice, double price, int quantity, int lowStockThreshold,
                       int supplierId, String supplierName, String batchNo, String mfgDate,
                       String expiryDate, String imageUrl, String createdAt, String updatedAt) {
            this.id = id;
            this.sku = sku;
            this.name = name;
            this.category = category;
            this.description = description;
            this.purchasePrice = purchasePrice;
            this.price = price;
            this.quantity = quantity;
            this.lowStockThreshold = lowStockThreshold;
            this.supplierId = supplierId;
            this.supplierName = supplierName;
            this.batchNo = batchNo;
            this.mfgDate = mfgDate;
            this.expiryDate = expiryDate;
            this.imageUrl = imageUrl;
            this.createdAt = createdAt;
            this.updatedAt = updatedAt;
        }

        public Product copy() {
            return new Product(id, sku, name, category, description, purchasePrice, price,
                    quantity, lowStockThreshold, supplierId, supplierName, batchNo,
                    mfgDate, expiryDate, imageUrl, createdAt, updatedAt);
        }
    }

    public static class InventoryHistory {
        public int id;
        public int productId;
        public String productName;
        public String sku;
        public int change;
        public int previousQty;
        public int newQty;
        public String reason;
        public String actor;
        public String createdAt;

        public InventoryHistory(int id, int productId, String productName, String sku,
                                int change, int previousQty, int newQty, String reason,
                                String actor, String createdAt) {
            this.id = id;
            this.productId = productId;
            this.productName = productName;
            this.sku = sku;
            this.change = change;
            this.previousQty = previousQty;
            this.newQty = newQty;
            this.reason = reason;
            this.actor = actor;
            this.createdAt = createdAt;
        }
    }

    public static class OrderItem {
        public int productId;
        public String sku;
        public String name;
        public double unitPrice;
        public int quantity;
        public double lineTotal;

        public OrderItem(int productId, String sku, String name, double unitPrice, int quantity, double lineTotal) {
            this.productId = productId;
            this.sku = sku;
            this.name = name;
            this.unitPrice = unitPrice;
            this.quantity = quantity;
            this.lineTotal = lineTotal;
        }
    }

    public static class TimelineEvent {
        public String status;
        public String note;
        public String timestamp;

        public TimelineEvent(String status, String note, String timestamp) {
            this.status = status;
            this.note = note;
            this.timestamp = timestamp;
        }
    }

    public static class Order {
        public int id;
        public String orderRef;
        public String trackingToken;
        public int customerId; // 0 for guest
        public String customerName;
        public String customerEmail;
        public String customerPhone;
        public String shippingAddress;
        public boolean isGuest;
        public List<OrderItem> items = new ArrayList<>();
        public double subtotal;
        public double tax;
        public double discount;
        public double total;
        public String paymentMethod;
        public String status;
        public boolean stockDeducted;
        public boolean stockRestored;
        public List<TimelineEvent> timeline = new ArrayList<>();
        public String createdAt;
        public String updatedAt;
    }

    public static class OrderHistory {
        public int id;
        public int orderId;
        public String orderRef;
        public String fromStatus;
        public String toStatus;
        public String note;
        public String actor;
        public String timestamp;

        public OrderHistory(int id, int orderId, String orderRef, String fromStatus,
                            String toStatus, String note, String actor, String timestamp) {
            this.id = id;
            this.orderId = orderId;
            this.orderRef = orderRef;
            this.fromStatus = fromStatus;
            this.toStatus = toStatus;
            this.note = note;
            this.actor = actor;
            this.timestamp = timestamp;
        }
    }

    public static class Payment {
        public int id;
        public String source; // online | pos
        public String reference;
        public String method;
        public double amount;
        public String status; // Paid | Pending | Refunded
        public String timestamp;

        public Payment(int id, String source, String reference, String method,
                       double amount, String status, String timestamp) {
            this.id = id;
            this.source = source;
            this.reference = reference;
            this.method = method;
            this.amount = amount;
            this.status = status;
            this.timestamp = timestamp;
        }
    }

    public static class Sale {
        public int id;
        public int invoiceNo;
        public String source; // online | pos
        public String orderRef;
        public List<OrderItem> items = new ArrayList<>();
        public double subtotal;
        public double discount;
        public double tax;
        public double total;
        public String paymentMethod;
        public String customerName;
        public String dateTime;
    }

    public static class Notification {
        public int id;
        public String type;
        public String title;
        public String message;
        public boolean read;
        public String createdAt;

        public Notification(int id, String type, String title, String message, boolean read, String createdAt) {
            this.id = id;
            this.type = type;
            this.title = title;
            this.message = message;
            this.read = read;
            this.createdAt = createdAt;
        }
    }

    public static class UndoAction {
        public String actionType; // ADD_PRODUCT | UPDATE_PRODUCT | DELETE_PRODUCT
        public String label;
        public Product previousProduct;
        public int createdProductId;
        public String timestamp;

        public UndoAction(String actionType, String label, Product previousProduct,
                          int createdProductId, String timestamp) {
            this.actionType = actionType;
            this.label = label;
            this.previousProduct = previousProduct;
            this.createdProductId = createdProductId;
            this.timestamp = timestamp;
        }
    }
}
