// Upgraded Smart Shop Frontend — connects directly to Java Main.java on port 8080
const $ = (id) => document.getElementById(id);

let token = null;
let currentUser = null;
let authRole = "customer";
let authMode = "login";
let adminKeyVerified = false;
let verifiedAdminKey = "";

let shopProducts = [];
let bag = [];
let invTab = "all";
let invProducts = [];
let posCart = [];

function esc(v) {
  return String(v ?? "").replace(/[&<>"']/g, (c) => ({
    "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;"
  }[c]));
}

function money(v) {
  return "Rs. " + Number(v || 0).toLocaleString("en-PK", { maximumFractionDigits: 2 });
}

function toast(msg) {
  $("toast").textContent = msg;
  $("toast").classList.add("show");
  setTimeout(() => $("toast").classList.remove("show"), 3000);
}

async function api(url, options = {}) {
  const headers = { ...(options.headers || {}) };
  if (token) headers.Authorization = "Bearer " + token;
  if (options.body && !headers["Content-Type"]) headers["Content-Type"] = "application/json";
  const res = await fetch(url, { ...options, headers });
  const text = await res.text();
  const data = text ? JSON.parse(text) : {};
  if (!res.ok) throw new Error(data.error || "Request failed.");
  return data;
}

// ---------- STOREFRONT VIEWS ----------
function showStoreView(name) {
  ["Shop", "Track", "Account", "Confirmed"].forEach((v) => {
    $("view" + v).classList.toggle("hidden", v.toLowerCase() !== name);
  });
  if (name === "account") loadMyOrders();
}

document.querySelectorAll("[data-store-view]").forEach((b) => {
  b.addEventListener("click", () => showStoreView(b.dataset.storeView));
});

async function loadShop() {
  const qs = new URLSearchParams({
    search: $("shopSearch").value,
    category: $("shopCategory").value,
    sortBy: $("shopSort").value.split("-")[0],
    sortOrder: $("shopSort").value.split("-")[1],
    algorithm: $("shopAlgo").value,
  });
  const [prods, cats] = await Promise.all([
    api("/api/products?" + qs),
    api("/api/categories"),
  ]);
  shopProducts = prods;

  const sel = $("shopCategory");
  if (sel.options.length === 1) {
    cats.forEach((c) => {
      const opt = document.createElement("option");
      opt.value = c.name;
      opt.textContent = c.name;
      sel.appendChild(opt);
    });
  }

  $("productGrid").innerHTML = prods.map((p) => `
    <article class="product-card">
      <div class="meta">${esc(p.category)} · ${p.isExpired ? "Expired" : p.quantity === 0 ? "Out of stock" : p.quantity + " in stock"}</div>
      <h3>${esc(p.name)}</h3>
      <div class="meta">SKU ${esc(p.sku)} · Batch ${esc(p.batchNo)}</div>
      <div class="price">${money(p.price)}</div>
      <button class="primary" ${p.sellable ? "" : "disabled"} onclick="addToBag(${p.id})">
        ${p.isExpired ? "Unavailable" : p.quantity === 0 ? "Sold Out" : "Add to Bag"}
      </button>
    </article>
  `).join("") || "<p class='muted'>No products found.</p>";
}

["shopSearch", "shopCategory", "shopSort", "shopAlgo"].forEach((id) => {
  $(id).addEventListener(id === "shopSearch" ? "input" : "change", loadShop);
});

window.addToBag = (id) => {
  const p = shopProducts.find((x) => x.id === id);
  if (!p || !p.sellable) return;
  const ex = bag.find((i) => i.product.id === id);
  if (ex) {
    if (ex.qty + 1 > p.quantity) return toast("Only " + p.quantity + " available.");
    ex.qty++;
  } else {
    bag.push({ product: p, qty: 1 });
  }
  renderBag();
  toast("Added " + p.name + " to bag.");
};

function renderBag() {
  const count = bag.reduce((s, i) => s + i.qty, 0);
  const sub = bag.reduce((s, i) => s + i.product.price * i.qty, 0);
  const tax = Math.round(sub * 0.05 * 100) / 100;
  $("bagCount").textContent = count;
  $("bagItems").innerHTML = bag.map((i, idx) => `
    <div class="row-between">
      <span>${esc(i.product.name)} × ${i.qty}</span>
      <button class="secondary" onclick="bag.splice(${idx},1);renderBag();">Remove</button>
    </div>
  `).join("") || "<p class='muted'>Bag is empty.</p>";
  $("bagSummary").innerHTML = `<div><small>Subtotal</small><strong>${money(sub)}</strong></div><div><small>Total (+5% tax)</small><strong>${money(sub + tax)}</strong></div>`;
}

$("openBagBtn").onclick = () => { renderBag(); $("bagDrawer").classList.remove("hidden"); };
$("closeBagBtn").onclick = () => $("bagDrawer").classList.add("hidden");

$("checkoutForm").onsubmit = async (e) => {
  e.preventDefault();
  if (!bag.length) return toast("Bag is empty.");
  const fd = Object.fromEntries(new FormData(e.target));
  try {
    const res = await api("/api/orders", {
      method: "POST",
      body: JSON.stringify({ ...fd, items: bag.map((i) => ({ productId: i.product.id, quantity: i.qty })) }),
    });
    bag = [];
    renderBag();
    $("bagDrawer").classList.add("hidden");
    $("confirmRef").textContent = res.order.orderRef;
    $("confirmToken").textContent = res.order.trackingToken;
    $("confirmSummary").textContent = `Total: ${money(res.order.total)} · Status: ${res.order.status}`;
    showStoreView("confirmed");
    loadShop();
  } catch (err) { toast(err.message); }
};

$("trackForm").onsubmit = async (e) => {
  e.preventDefault();
  const fd = Object.fromEntries(new FormData(e.target));
  try {
    const res = await api(`/api/orders/track?ref=${encodeURIComponent(fd.ref)}&token=${encodeURIComponent(fd.token)}`);
    const o = res.order;
    $("trackResult").classList.remove("hidden");
    $("trackResult").innerHTML = `<h3>${esc(o.orderRef)} — ${esc(o.status)}</h3><p class="muted">${esc(o.customerName)} · ${money(o.total)}</p>`
      + o.timeline.map((t) => `<p class="meta"><strong>${esc(t.status)}</strong>: ${esc(t.note)}</p>`).join("");
  } catch (err) { toast(err.message); }
};

// ---------- AUTH MODAL (Customer | Admin inside modal; Admin key FIRST) ----------
function openAuthModal(role = "customer") {
  authRole = role;
  authMode = "login";
  adminKeyVerified = false;
  verifiedAdminKey = "";
  $("adminKeyInput").value = "";
  $("adminKeyError").classList.add("hidden");
  $("authError").classList.add("hidden");
  syncAuthUi();
  $("authModal").classList.remove("hidden");
}

function syncAuthUi() {
  $("roleCustomerBtn").classList.toggle("active", authRole === "customer");
  $("roleAdminBtn").classList.toggle("active", authRole === "admin");
  const needKey = authRole === "admin" && !adminKeyVerified;
  $("adminKeyForm").classList.toggle("hidden", !needKey);
  $("authForm").classList.toggle("hidden", needKey);
  $("authTitle").textContent = needKey ? "Admin Verification" : authMode === "login" ? (authRole === "admin" ? "Admin Sign In" : "Sign In") : "Create Account";
  $("authSubtitle").textContent = needKey
    ? "Enter the admin authorization key before signing in or signing up."
    : authRole === "admin" ? "Authorization verified." : "Access your profile and orders.";
  $("authNameWrap").classList.toggle("hidden", authMode !== "signup");
  $("authPhoneWrap").classList.toggle("hidden", !(authMode === "signup" && authRole === "customer"));
  $("authSubmitBtn").textContent = authMode === "login" ? `Sign In as ${authRole}` : `Sign Up as ${authRole}`;
  $("toggleAuthModeBtn").textContent = authMode === "login" ? "New here? Create an account" : "Already have an account? Sign in";
}

$("navAccountBtn").onclick = () => {
  if (currentUser?.role === "customer") showStoreView("account");
  else openAuthModal("customer");
};
$("footerAdminBtn").onclick = () => {
  if (currentUser?.role === "admin") openAdmin();
  else openAuthModal("admin");
};
$("closeAuthBtn").onclick = () => $("authModal").classList.add("hidden");
$("roleCustomerBtn").onclick = () => { authRole = "customer"; adminKeyVerified = false; verifiedAdminKey = ""; $("adminKeyError").classList.add("hidden"); syncAuthUi(); };
$("roleAdminBtn").onclick = () => { authRole = "admin"; $("authError").classList.add("hidden"); syncAuthUi(); };
$("toggleAuthModeBtn").onclick = () => { authMode = authMode === "login" ? "signup" : "login"; syncAuthUi(); };

$("adminKeyForm").onsubmit = async (e) => {
  e.preventDefault();
  const key = $("adminKeyInput").value.trim();
  try {
    await api("/api/auth/admin/verify-key", { method: "POST", body: JSON.stringify({ authKey: key }) });
    adminKeyVerified = true;
    verifiedAdminKey = key;
    $("adminKeyError").classList.add("hidden");
    syncAuthUi();
  } catch (err) {
    adminKeyVerified = false;
    $("adminKeyError").textContent = err.message;
    $("adminKeyError").classList.remove("hidden");
  }
};

$("authForm").onsubmit = async (e) => {
  e.preventDefault();
  const payload = {
    name: $("authName").value,
    email: $("authEmail").value,
    phone: $("authPhone").value,
    password: $("authPassword").value,
    authKey: verifiedAdminKey,
  };
  try {
    const res = await api(`/api/auth/${authRole}/${authMode}`, { method: "POST", body: JSON.stringify(payload) });
    token = res.token;
    currentUser = res.user;
    $("authModal").classList.add("hidden");
    if (currentUser.role === "admin") openAdmin();
    else {
      $("navAccountBtn").textContent = "My Account";
      $("accountEmail").textContent = currentUser.email;
      $("profName").value = currentUser.name;
      $("profPhone").value = currentUser.phone || "";
      $("chkName").value = currentUser.name;
      $("chkEmail").value = currentUser.email;
      $("chkPhone").value = currentUser.phone || "";
      showStoreView("account");
    }
    toast("Signed in as " + currentUser.name);
  } catch (err) {
    $("authError").textContent = err.message;
    $("authError").classList.remove("hidden");
  }
};

async function loadMyOrders() {
  if (!currentUser || currentUser.role !== "customer") return;
  const list = await api("/api/customer/orders");
  $("myOrdersBody").innerHTML = list.map((o) => `<tr><td>${esc(o.orderRef)}</td><td>${esc(o.status)}</td><td>${money(o.total)}</td></tr>`).join("") || "<tr><td colspan='3'>No orders yet.</td></tr>";
}

$("profileForm").onsubmit = async (e) => {
  e.preventDefault();
  const fd = Object.fromEntries(new FormData(e.target));
  const res = await api("/api/customer/profile", { method: "PUT", body: JSON.stringify(fd) });
  currentUser = res.user;
  toast(res.message);
};

async function logout() {
  try { await api("/api/auth/logout", { method: "POST" }); } catch {}
  token = null;
  currentUser = null;
  $("navAccountBtn").textContent = "Sign In";
  $("adminApp").classList.add("hidden");
  $("storeApp").classList.remove("hidden");
  showStoreView("shop");
  toast("Signed out.");
}
$("customerLogoutBtn").onclick = logout;
$("adminLogoutBtn").onclick = logout;
$("backToStoreBtn").onclick = () => { $("adminApp").classList.add("hidden"); $("storeApp").classList.remove("hidden"); loadShop(); };

// ---------- ADMIN PORTAL ----------
function openAdmin() {
  $("storeApp").classList.add("hidden");
  $("adminApp").classList.remove("hidden");
  showAdminView("overview");
}

function showAdminView(name) {
  document.querySelectorAll(".admin-view").forEach((v) => v.classList.add("hidden"));
  $("admin" + name[0].toUpperCase() + name.slice(1)).classList.remove("hidden");
  document.querySelectorAll("[data-admin-view]").forEach((b) => b.classList.toggle("active", b.dataset.adminView === name));
  if (name === "overview") loadDashboard();
  if (name === "inventory" || name === "pos") loadAdminProducts();
  if (name === "orders") loadOrders();
  if (name === "reports") loadReports();
  if (name === "notifications") loadNotifications();
  if (name === "dsa") loadDsaStatus();
}
document.querySelectorAll("[data-admin-view]").forEach((b) => b.onclick = () => showAdminView(b.dataset.adminView));

async function loadDashboard() {
  const d = await api("/api/admin/dashboard");
  $("kpiGrid").innerHTML = [
    ["Total Products", d.totalProducts], ["Inventory Value", money(d.totalInventoryValue)],
    ["Total Revenue", money(d.totalRevenue)], ["Orders", d.totalOrders],
    ["Customers", d.totalCustomers], ["Low Stock", d.lowStockCount],
    ["Out of Stock", d.outOfStockCount], ["Expired / Soon", `${d.expiredCount} / ${d.expiringSoonCount}`]
  ].map(([k, v]) => `<div class="kpi"><small>${k}</small><strong>${v}</strong></div>`).join("");
}

document.querySelectorAll("#invTabs .tab").forEach((t) => {
  t.onclick = () => {
    invTab = t.dataset.tab;
    document.querySelectorAll("#invTabs .tab").forEach((x) => x.classList.toggle("active", x === t));
    loadAdminProducts();
  };
});

async function loadAdminProducts() {
  invProducts = await api("/api/admin/products?tab=" + invTab);
  $("invBody").innerHTML = invProducts.map((p) => `
    <tr>
      <td><strong>${esc(p.name)}</strong></td><td>${esc(p.sku)}</td><td>${money(p.price)}</td><td>${p.quantity}</td>
      <td>${esc(p.expiryDate || "—")}</td>
      <td>${p.isExpired ? "Expired" : p.quantity === 0 ? "Out of stock" : p.isLowStock ? "Low stock" : "Available"}</td>
      <td><button class="secondary" onclick="editProd(${p.id})">Edit</button> <button class="danger" onclick="delProd(${p.id})">Delete</button></td>
    </tr>
  `).join("") || "<tr><td colspan='7'>No products.</td></tr>";

  $("posProducts").innerHTML = invProducts.map((p) => `
    <button class="pos-item" ${p.sellable ? "" : "disabled"} onclick="addPos(${p.id})">
      <strong>${esc(p.name)}</strong><br/>${money(p.price)} · ${p.quantity} left
    </button>
  `).join("");
}

$("toggleAddBtn").onclick = () => { $("productForm").reset(); $("pfId").value = ""; $("productFormTitle").textContent = "Add Product"; $("productForm").classList.remove("hidden"); };
$("cancelProductBtn").onclick = () => $("productForm").classList.add("hidden");

window.editProd = (id) => {
  const p = invProducts.find((x) => x.id === id);
  if (!p) return;
  $("productForm").classList.remove("hidden");
  $("productFormTitle").textContent = "Edit Product #" + p.id;
  $("pfId").value = p.id;
  const f = $("productForm");
  f.name.value = p.name; f.sku.value = p.sku; f.category.value = p.category;
  f.purchasePrice.value = p.purchasePrice; f.price.value = p.price;
  f.quantity.value = p.quantity; f.lowStockThreshold.value = p.lowStockThreshold;
  f.expiryDate.value = p.expiryDate;
};

$("productForm").onsubmit = async (e) => {
  e.preventDefault();
  const fd = Object.fromEntries(new FormData(e.target));
  try {
    const res = fd.id
      ? await api("/api/admin/products/" + fd.id, { method: "PUT", body: JSON.stringify(fd) })
      : await api("/api/admin/products", { method: "POST", body: JSON.stringify(fd) });
    $("productForm").classList.add("hidden");
    loadAdminProducts();
    toast(res.message);
  } catch (err) { toast(err.message); }
};

window.delProd = async (id) => {
  if (!confirm("Delete this product?")) return;
  const res = await api("/api/admin/products/" + id, { method: "DELETE" });
  loadAdminProducts();
  toast(res.message);
};

$("undoBtn").onclick = async () => {
  try { const res = await api("/api/admin/undo", { method: "POST" }); loadAdminProducts(); toast(res.message); }
  catch (err) { toast(err.message); }
};

const STATUSES = ["Pending","Confirmed","Processing","Packed","Shipped","Out for Delivery","Delivered","Cancelled"];
async function loadOrders() {
  const res = await api("/api/admin/orders");
  $("queueBanner").textContent = res.queue.length ? "FIFO Queue (Front → Rear): " + res.queue.join(" → ") : "FIFO Queue is empty.";
  $("ordersBody").innerHTML = res.orders.map((o) => `
    <tr>
      <td><strong>${esc(o.orderRef)}</strong></td><td>${esc(o.customerName)}</td><td>${esc(o.status)}</td><td>${money(o.total)}</td>
      <td><select onchange="setOrderStatus(${o.id}, this.value)">${STATUSES.map((s) => `<option ${s === o.status ? "selected" : ""}>${s}</option>`).join("")}</select></td>
    </tr>
  `).join("") || "<tr><td colspan='5'>No orders yet.</td></tr>";
}
window.setOrderStatus = async (id, status) => {
  try { const res = await api(`/api/admin/orders/${id}/status`, { method: "PATCH", body: JSON.stringify({ status }) }); loadOrders(); toast(res.message); }
  catch (err) { toast(err.message); }
};
$("dequeueBtn").onclick = async () => {
  try { const res = await api("/api/admin/orders/dequeue", { method: "POST" }); loadOrders(); toast(res.message); }
  catch (err) { toast(err.message); }
};

function renderPosCart() {
  $("posCart").innerHTML = posCart.map((i, idx) => `<div class="row-between"><span>${esc(i.product.name)} × ${i.qty}</span><button class="secondary" onclick="posCart.splice(${idx},1);renderPosCart();">×</button></div>`).join("");
}

window.addPos = (id) => {
  const p = invProducts.find((x) => x.id === id);
  if (!p) return;
  const ex = posCart.find((i) => i.product.id === id);
  if (ex) { if (ex.qty + 1 <= p.quantity) ex.qty++; } else posCart.push({ product: p, qty: 1 });
  renderPosCart();
};

$("posCheckoutBtn").onclick = async () => {
  if (!posCart.length) return toast("POS cart is empty.");
  try {
    const res = await api("/api/admin/pos/checkout", {
      method: "POST",
      body: JSON.stringify({
        items: posCart.map((i) => ({ productId: i.product.id, quantity: i.qty })),
        discountPercent: Number($("posDisc").value || 0),
        taxPercent: Number($("posTax").value || 0),
        paymentMethod: $("posMethod").value,
      }),
    });
    posCart = [];
    $("posCart").innerHTML = "";
    const s = res.sale;
    $("receiptBox").classList.remove("hidden");
    $("receiptBox").innerHTML = `<h3>Receipt #${s.invoiceNo}</h3><p class="muted">${esc(s.paymentMethod)} · Total: <strong>${money(s.total)}</strong></p><button class="secondary" onclick="window.print()">Print Receipt</button>`;
    loadAdminProducts();
    toast(res.message);
  } catch (err) { toast(err.message); }
};

async function loadReports() {
  const r = await api("/api/admin/sales");
  $("reportStats").innerHTML = [
    ["Total Revenue", money(r.totalRevenue)], ["Online Revenue", money(r.onlineRevenue)],
    ["POS Revenue", money(r.posRevenue)], ["Transactions", r.transactionCount]
  ].map(([k, v]) => `<div class="kpi"><small>${k}</small><strong>${v}</strong></div>`).join("");
  $("salesBody").innerHTML = r.sales.map((s) => `<tr><td>#${s.invoiceNo}</td><td>${esc(s.source)}</td><td>${esc(s.customerName)}</td><td>${esc(s.paymentMethod)}</td><td>${money(s.total)}</td><td>${esc(s.dateTime.slice(0, 16))}</td></tr>`).join("");
}

$("csvBtn").onclick = async () => {
  const res = await fetch("/api/admin/sales/export-csv", { headers: { Authorization: "Bearer " + token } });
  const blob = await res.blob();
  const a = document.createElement("a");
  a.href = URL.createObjectURL(blob);
  a.download = "smart-shop-sales.csv";
  a.click();
};

async function loadNotifications() {
  const list = await api("/api/admin/notifications");
  $("notifList").innerHTML = list.map((n) => `<div><strong>${esc(n.title)}</strong><div class="meta">${esc(n.message)}</div></div>`).join("") || "<p class='muted'>No notifications.</p>";
}
$("readAllBtn").onclick = async () => { await api("/api/admin/notifications/read-all", { method: "PATCH" }); loadNotifications(); toast("Marked all read."); };

async function loadDsaStatus() {
  const s = await api("/api/admin/dsa/status");
  $("dsaStats").innerHTML = [
    ["Array Length", s.arrayLength], ["Undo Stack (LIFO)", `${s.undoStackSize} (${s.undoPeek})`],
    ["Order Queue (FIFO)", `${s.orderQueueSize} (${s.orderQueuePeek})`], ["HashSet SKUs", s.hashSetSize]
  ].map(([k, v]) => `<div class="kpi"><small>${k}</small><strong>${esc(v)}</strong></div>`).join("");
}
$("dsaBinBtn").onclick = async () => {
  const r = await api("/api/admin/dsa/binary-search?id=" + $("dsaBinId").value);
  $("dsaBinOut").textContent = r.steps.map((s) => `Step ${s.step}: low=${s.low}, mid=${s.mid}, high=${s.high} -> ${s.note}`).join("\n") + "\nResult: " + r.found;
};
$("dsaSortBtn").onclick = async () => {
  const r = await api("/api/admin/dsa/sort?algorithm=" + $("dsaSortAlgo").value + "&by=price&order=asc");
  $("dsaSortOut").textContent = `Comparisons: ${r.comparisons}\nSwaps/Shifts: ${r.swapsOrShifts}\nTop 5: ` + r.preview.map((p) => `${p.name} (${p.price})`).join(", ");
};
$("dsaLinBtn").onclick = async () => {
  const r = await api("/api/admin/dsa/linear-search?q=" + encodeURIComponent($("dsaLinQ").value));
  $("dsaLinOut").textContent = `Checked ${r.checkedCount} elements\nMatches: ` + (r.matches.join(", ") || "None");
};
$("dsaSkuBtn").onclick = async () => {
  const r = await api("/api/admin/dsa/hashset?sku=" + encodeURIComponent($("dsaSku").value));
  $("dsaSkuOut").textContent = `contains("${r.sku}") = ${r.exists}\nHashSet size = ${r.size}`;
};

loadShop();
