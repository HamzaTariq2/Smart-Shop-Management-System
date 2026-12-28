# Smart Shop Management System (Basic Java + DSA)

Clean, short upgrade of your original files (`Product.java`, `sales.java` -> `Sale.java`, `ProductDSA.java`, `Main.java`).

## Folder Structure
- **`backend/`**
  - `Product.java` — Product model (upgraded from original `Product.java`)
  - `Sale.java` — Order / sale model (upgraded from original `sales.java`)
  - `User.java` — Admin & Customer account (no employees)
  - `ProductDSA.java` — All basic DSA concepts in one short file (upgraded from original `ProductDSA.java`)
  - `Main.java` — Simple Java HTTP server, Auth, and JSON file persistence (`data/`)
- **`frontend/`**
  - `index.html`, `style.css`, `app.js` — Clean UI (Admin is inside the Sign In modal and footer, not in the top bar)

## Run Command
From inside this folder:
```bash
javac -d out backend/*.java
java -cp out Main
```
Open **http://localhost:8080**.  
Default local admin key: `dsa` (override with `ADMIN_AUTH_KEY` environment variable).

## Where Each DSA Concept Is (all inside `backend/ProductDSA.java`)
1. **Arrays** — `products[]` (stores items side-by-side, `O(1)` index access)
2. **Strings** — `reverse()`, `isPalindrome()` (character array two-pointer loop)
3. **Stack (LIFO)** — `undoStack[]`, `pushUndo()`, `popUndo()` (undo admin edits)
4. **Queue (FIFO)** — `queue[]`, `enqueue()`, `dequeue()` (process pending orders in order)
5. **HashMap & HashSet** — `byId` (instant ID lookup), `usedSkus` (block duplicate SKUs)
6. **Linear Search** — `linearSearch()` (checks one by one, `O(n)`)
7. **Binary Search** — `binarySearchById()` (sorts first, halves range, `O(log n)`)
8. **Frequency Counting** — `countCategories()`, `areAnagrams()`
9. **Bubble & Selection Sort** — `bubbleSort()`, `selectionSort()` (`O(n^2)`)
