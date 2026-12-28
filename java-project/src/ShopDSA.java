import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;

/**
 * Beginner-friendly DSA implementations for Smart Shop Management System.
 * Covers: Arrays, Strings, Stack (LIFO), Queue (FIFO), HashMap, HashSet,
 * Linear Search, Binary Search, Bubble Sort, Selection Sort, Insertion Sort.
 */
public class ShopDSA {

    // 1. MANUAL CASE-INSENSITIVE STRING COMPARISON (no built-in compareToIgnoreCase)
    public static int compareStrings(String a, String b) {
        int i = 0;
        while (i < a.length() && i < b.length()) {
            char c1 = a.charAt(i);
            char c2 = b.charAt(i);
            if (c1 >= 'A' && c1 <= 'Z') c1 = (char) (c1 + 32);
            if (c2 >= 'A' && c2 <= 'Z') c2 = (char) (c2 + 32);
            if (c1 != c2) return c1 - c2;
            i++;
        }
        return a.length() - b.length();
    }

    // 2. STACK (LIFO) FOR UNDOING RECENT ADMIN PRODUCT ACTIONS
    public static class UndoStack {
        private final Models.UndoAction[] data;
        private int top = -1;

        public UndoStack(int capacity) {
            this.data = new Models.UndoAction[capacity];
        }

        public void push(Models.UndoAction action) {
            if (top + 1 >= data.length) {
                for (int i = 0; i < data.length - 1; i++) {
                    data[i] = data[i + 1];
                }
                top = data.length - 2;
            }
            data[++top] = action;
        }

        public Models.UndoAction pop() {
            if (top < 0) return null;
            Models.UndoAction item = data[top];
            data[top--] = null;
            return item;
        }

        public Models.UndoAction peek() {
            return top < 0 ? null : data[top];
        }

        public int size() {
            return top + 1;
        }

        public List<Models.UndoAction> toList() {
            List<Models.UndoAction> out = new ArrayList<>();
            for (int i = top; i >= 0; i--) {
                out.add(data[i]);
            }
            return out;
        }
    }

    // 3. QUEUE (FIFO) FOR PROCESSING CUSTOMER ORDERS
    public static class OrderQueue {
        private final String[] items;
        private int front = 0;
        private int rear = -1;
        private int count = 0;

        public OrderQueue(int capacity) {
            this.items = new String[capacity];
        }

        public boolean enqueue(String orderRef) {
            if (count >= items.length) return false;
            for (int i = 0; i < count; i++) {
                if (items[(front + i) % items.length].equals(orderRef)) {
                    return false; // avoid duplicates
                }
            }
            rear = (rear + 1) % items.length;
            items[rear] = orderRef;
            count++;
            return true;
        }

        public String dequeue() {
            if (count == 0) return null;
            String value = items[front];
            front = (front + 1) % items.length;
            count--;
            return value;
        }

        public String peek() {
            return count == 0 ? null : items[front];
        }

        public void removeByRef(String orderRef) {
            List<String> keep = new ArrayList<>();
            for (int i = 0; i < count; i++) {
                String current = items[(front + i) % items.length];
                if (!current.equals(orderRef)) keep.add(current);
            }
            front = 0;
            rear = -1;
            count = 0;
            for (String ref : keep) enqueue(ref);
        }

        public int size() {
            return count;
        }

        public List<String> toList() {
            List<String> out = new ArrayList<>();
            for (int i = 0; i < count; i++) {
                out.add(items[(front + i) % items.length]);
            }
            return out;
        }
    }

    // 4. HASHMAP (productId -> Product) & 5. HASHSET (Unique SKUs)
    public static class ProductIndex {
        private final HashMap<Integer, Models.Product> map = new HashMap<>();
        private final HashSet<String> skuSet = new HashSet<>();

        public void rebuild(Models.Product[] products, int count) {
            map.clear();
            skuSet.clear();
            for (int i = 0; i < count; i++) {
                Models.Product p = products[i];
                map.put(p.id, p);
                skuSet.add(p.sku.toLowerCase());
            }
        }

        public Models.Product get(int id) {
            return map.get(id);
        }

        public boolean containsKey(int id) {
            return map.containsKey(id);
        }

        public boolean containsSku(String sku) {
            return skuSet.contains(sku.trim().toLowerCase());
        }

        public int skuCount() {
            return skuSet.size();
        }
    }

    // 6. LINEAR SEARCH (checks array elements one by one by name, ID, SKU, or category)
    public static class LinearSearchResult {
        public List<Models.Product> matches = new ArrayList<>();
        public int checkedCount = 0;
    }

    public static LinearSearchResult linearSearch(Models.Product[] products, int count, String keyword) {
        String q = keyword == null ? "" : keyword.trim().toLowerCase();
        LinearSearchResult result = new LinearSearchResult();

        for (int i = 0; i < count; i++) {
            Models.Product p = products[i];
            result.checkedCount++;
            boolean match = q.isEmpty()
                    || p.name.toLowerCase().contains(q)
                    || p.sku.toLowerCase().contains(q)
                    || p.category.toLowerCase().contains(q)
                    || String.valueOf(p.id).equals(q);
            if (match) {
                result.matches.add(p);
            }
        }
        return result;
    }

    // 7. BINARY SEARCH BY ID (copies and Insertion-Sorts by ID first)
    public static class BinaryStep {
        public int step;
        public int low;
        public int mid;
        public int high;
        public int midId;
        public String note;

        public BinaryStep(int step, int low, int mid, int high, int midId, String note) {
            this.step = step;
            this.low = low;
            this.mid = mid;
            this.high = high;
            this.midId = midId;
            this.note = note;
        }
    }

    public static class BinarySearchResult {
        public Models.Product found;
        public int sortedIndex = -1;
        public List<BinaryStep> steps = new ArrayList<>();
    }

    public static BinarySearchResult binarySearchById(Models.Product[] products, int count, int targetId) {
        Models.Product[] arr = new Models.Product[count];
        for (int i = 0; i < count; i++) arr[i] = products[i];

        // Insertion Sort by ID ascending before Binary Search
        for (int i = 1; i < count; i++) {
            Models.Product key = arr[i];
            int j = i - 1;
            while (j >= 0 && arr[j].id > key.id) {
                arr[j + 1] = arr[j];
                j--;
            }
            arr[j + 1] = key;
        }

        BinarySearchResult res = new BinarySearchResult();
        int low = 0, high = count - 1, step = 0;

        while (low <= high) {
            step++;
            int mid = (low + high) / 2;
            int midId = arr[mid].id;

            if (midId == targetId) {
                res.found = arr[mid];
                res.sortedIndex = mid;
                res.steps.add(new BinaryStep(step, low, mid, high, midId, "Match found at index " + mid));
                return res;
            } else if (midId < targetId) {
                res.steps.add(new BinaryStep(step, low, mid, high, midId, midId + " < " + targetId + " (right half)"));
                low = mid + 1;
            } else {
                res.steps.add(new BinaryStep(step, low, mid, high, midId, midId + " > " + targetId + " (left half)"));
                high = mid - 1;
            }
        }
        return res;
    }

    // SORT HELPER
    private static int compareByField(Models.Product a, Models.Product b, String by) {
        if ("name".equals(by)) return compareStrings(a.name, b.name);
        if ("price".equals(by)) return Double.compare(a.price, b.price);
        if ("quantity".equals(by)) return Integer.compare(a.quantity, b.quantity);
        return Integer.compare(a.id, b.id);
    }

    public static class SortResult {
        public Models.Product[] items;
        public String algorithm;
        public int comparisons = 0;
        public int swapsOrShifts = 0;

        public SortResult(Models.Product[] items, String algorithm) {
            this.items = items;
            this.algorithm = algorithm;
        }
    }

    private static Models.Product[] copySlice(Models.Product[] products, int count) {
        Models.Product[] arr = new Models.Product[count];
        for (int i = 0; i < count; i++) arr[i] = products[i];
        return arr;
    }

    // 8. BUBBLE SORT
    public static SortResult bubbleSort(Models.Product[] products, int count, String by, boolean desc) {
        Models.Product[] arr = copySlice(products, count);
        SortResult res = new SortResult(arr, "bubble");
        for (int i = 0; i < count - 1; i++) {
            for (int j = 0; j < count - i - 1; j++) {
                res.comparisons++;
                int cmp = compareByField(arr[j], arr[j + 1], by);
                if (desc ? cmp < 0 : cmp > 0) {
                    Models.Product tmp = arr[j];
                    arr[j] = arr[j + 1];
                    arr[j + 1] = tmp;
                    res.swapsOrShifts++;
                }
            }
        }
        return res;
    }

    // 9. SELECTION SORT
    public static SortResult selectionSort(Models.Product[] products, int count, String by, boolean desc) {
        Models.Product[] arr = copySlice(products, count);
        SortResult res = new SortResult(arr, "selection");
        for (int i = 0; i < count - 1; i++) {
            int selected = i;
            for (int j = i + 1; j < count; j++) {
                res.comparisons++;
                int cmp = compareByField(arr[j], arr[selected], by);
                if (desc ? cmp > 0 : cmp < 0) selected = j;
            }
            if (selected != i) {
                Models.Product tmp = arr[i];
                arr[i] = arr[selected];
                arr[selected] = tmp;
                res.swapsOrShifts++;
            }
        }
        return res;
    }

    // 10. INSERTION SORT
    public static SortResult insertionSort(Models.Product[] products, int count, String by, boolean desc) {
        Models.Product[] arr = copySlice(products, count);
        SortResult res = new SortResult(arr, "insertion");
        for (int i = 1; i < count; i++) {
            Models.Product key = arr[i];
            int j = i - 1;
            while (j >= 0) {
                res.comparisons++;
                int cmp = compareByField(arr[j], key, by);
                if (desc ? cmp < 0 : cmp > 0) {
                    arr[j + 1] = arr[j];
                    res.swapsOrShifts++;
                    j--;
                } else {
                    break;
                }
            }
            arr[j + 1] = key;
        }
        return res;
    }

    public static SortResult sort(Models.Product[] products, int count, String algo, String by, boolean desc) {
        if ("selection".equals(algo)) return selectionSort(products, count, by, desc);
        if ("insertion".equals(algo)) return insertionSort(products, count, by, desc);
        return bubbleSort(products, count, by, desc);
    }
}
