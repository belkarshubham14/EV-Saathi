"use strict";

const adminTokenKey = "evsaathiAdminToken";
const adminLoginPanel = document.getElementById("adminLoginPanel");
const adminDashboard = document.getElementById("adminDashboard");
const adminMessage = document.getElementById("adminMessage");
const adminLogoutButton = document.getElementById("adminLogoutButton");
const adminSidebar = document.getElementById("adminSidebar");
let adminMap = null;

function setAdminMessage(message) {
    adminMessage.textContent = message;
    adminMessage.hidden = !message;
}

function rupees(amount) {
    return new Intl.NumberFormat("en-IN", {
        style: "currency",
        currency: "INR",
        maximumFractionDigits: 0
    }).format(Number(amount) || 0);
}

function appendCell(row, value) {
    const cell = document.createElement("td");
    cell.textContent = value == null || value === "" ? "—" : String(value);
    row.append(cell);
}

function renderAdminUsers(customers) {
    const rows = document.getElementById("adminCustomerRows");
    rows.replaceChildren();
    if (!customers.length) {
        const row = document.createElement("tr");
        const cell = document.createElement("td");
        cell.colSpan = 5;
        cell.textContent = "No customer accounts yet.";
        row.append(cell);
        rows.append(row);
        return;
    }
    customers.slice(0, 8).forEach(customer => {
        const row = document.createElement("tr");
        appendCell(row, customer.name);
        appendCell(row, customer.email);
        appendCell(row, customer.phone);
        appendCell(row, customer.totalBookings);
        appendCell(row, customer.confirmedBookings);
        rows.append(row);
    });
}

function renderRecentBookings(bookings) {
    const rows = document.getElementById("adminBookingRows");
    rows.replaceChildren();
    if (!bookings.length) {
        const row = document.createElement("tr");
        const cell = document.createElement("td");
        cell.colSpan = 5;
        cell.textContent = "No bookings yet.";
        row.append(cell);
        rows.append(row);
        return;
    }
    bookings.slice(0, 6).forEach(booking => {
        const row = document.createElement("tr");
        appendCell(row, `#EVB${String(booking.id).padStart(5, "0")}`);
        appendCell(row, booking.customerName);
        appendCell(row, booking.stationName);
        appendCell(row, "—");
        const statusCell = document.createElement("td");
        const status = document.createElement("span");
        const normalized = String(booking.status || "").toLowerCase();
        status.className = `admin-status${normalized === "cancelled" ? " cancelled" : normalized === "completed" ? " completed" : ""}`;
        status.textContent = booking.status || "Unknown";
        statusCell.append(status);
        row.append(statusCell);
        rows.append(row);
    });
}

function renderStationApplications(applications) {
    const rows = document.getElementById("adminStationApplicationRows");
    const notificationCount = document.getElementById("adminNotificationCount");
    notificationCount.textContent = applications.length;
    notificationCount.hidden = applications.length === 0;
    rows.replaceChildren();
    if (!applications.length) {
        const row = document.createElement("tr");
        const cell = document.createElement("td");
        cell.colSpan = 3;
        cell.textContent = "No pending partner requests.";
        row.append(cell);
        rows.append(row);
        return;
    }
    applications.slice(0, 6).forEach(application => {
        const row = document.createElement("tr");
        appendCell(row, application.name);
        appendCell(row, application.stationName);
        const actions = document.createElement("td");
        actions.className = "admin-application-actions";
        const approve = document.createElement("button");
        approve.type = "button";
        approve.textContent = "Approve";
        approve.addEventListener("click", () => updateStationApplication(application.id, "approve"));
        const reject = document.createElement("button");
        reject.type = "button";
        reject.textContent = "Reject";
        reject.addEventListener("click", () => updateStationApplication(application.id, "reject"));
        actions.append(approve, reject);
        row.append(actions);
        rows.append(row);
    });
}

function renderBookingChart(bookings) {
    const chart = document.getElementById("adminBookingChart");
    const buckets = ["Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun"].map(day => ({ day, count: 0 }));
    bookings.forEach(booking => {
        if (!booking.date) return;
        const date = new Date(`${booking.date}T00:00:00`);
        if (Number.isNaN(date.getTime())) return;
        const index = (date.getDay() + 6) % 7;
        buckets[index].count += 1;
    });
    const width = 500;
    const height = 140;
    const max = Math.max(1, ...buckets.map(item => item.count));
    const points = buckets.map((item, index) => {
        const x = 18 + index * ((width - 36) / 6);
        const y = height - 12 - (item.count / max) * (height - 35);
        return { x, y, ...item };
    });
    const line = points.map((point, index) =>
        `${index === 0 ? "M" : "L"} ${point.x} ${point.y}`).join(" ");
    const area = `${line} L ${points[points.length - 1].x} ${height - 12} L ${points[0].x} ${height - 12} Z`;
    chart.innerHTML = `
        <svg viewBox="0 0 ${width} ${height}" preserveAspectRatio="none" aria-hidden="true">
            <defs><linearGradient id="adminBookingFill" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#16834a" stop-opacity=".25"/><stop offset="1" stop-color="#16834a" stop-opacity=".02"/></linearGradient></defs>
            <path d="${area}" fill="url(#adminBookingFill)"></path>
            <path d="${line}" fill="none" stroke="#16834a" stroke-width="3" stroke-linecap="round" stroke-linejoin="round"></path>
            ${points.map(point => `<circle cx="${point.x}" cy="${point.y}" r="4" fill="#16834a" stroke="#fff" stroke-width="2"></circle>`).join("")}
        </svg>
        <div class="admin-chart-labels">${buckets.map(item => `<span>${item.day}</span>`).join("")}</div>`;
}

function renderStationDonut(active, inactive, total) {
    const activePercent = total ? active / total * 100 : 0;
    const inactivePercent = total ? inactive / total * 100 : 0;
    const inactiveEnd = activePercent + inactivePercent;
    document.getElementById("adminStationDonut").style.background =
        `conic-gradient(#16834a 0 ${activePercent}%,#d84c63 ${activePercent}% ${inactiveEnd}%,#4d7fc1 ${inactiveEnd}% 100%)`;
    document.getElementById("adminDonutTotal").textContent = total;
    document.getElementById("adminLegendActive").textContent = active;
    document.getElementById("adminLegendInactive").textContent = inactive;
}

function renderRevenue(deposits, payments) {
    document.getElementById("adminTotalDeposits").textContent = rupees(deposits);
    document.getElementById("adminTotalPayments").textContent = rupees(payments);
    const bars = document.getElementById("adminRevenueBars");
    const values = [deposits, payments].filter(value => Number(value) > 0);
    const max = Math.max(1, ...values);
    bars.replaceChildren();
    ["Deposits", "Payments"].forEach((label, index) => {
        const value = index === 0 ? deposits : payments;
        const bar = document.createElement("div");
        bar.className = "admin-revenue-bar";
        const height = value > 0 ? Math.max(12, Number(value) / max * 82) : 8;
        bar.innerHTML = `<i style="height:${height}px"></i><span>${label}</span>`;
        bars.append(bar);
    });
}

function initializeAdminMap(bookings) {
    if (!window.L) return;
    if (!adminMap) {
        adminMap = L.map("adminMap", { scrollWheelZoom: false }).setView([18.5204, 73.8567], 10);
        L.tileLayer("https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png", {
            maxZoom: 19,
            attribution: "&copy; OpenStreetMap"
        }).addTo(adminMap);
    }
    adminMap.eachLayer(layer => {
        if (layer instanceof L.Marker) adminMap.removeLayer(layer);
    });
    const stationLocations = [
        ["EV Power Hub", 18.5308, 73.8475],
        ["Green Charge Point", 18.5793, 73.9780],
        ["Smart EV Station", 18.5511, 73.9356]
    ];
    stationLocations.forEach(([name, lat, lng]) => {
        L.marker([lat, lng], {
            icon: L.divIcon({
                className: "admin-map-marker",
                html: "<span style='display:grid;width:28px;height:28px;place-items:center;border:2px solid #fff;border-radius:50%;background:#16834a;color:#fff;box-shadow:0 3px 8px rgba(0,0,0,.22)'>ϟ</span>",
                iconSize: [28, 28],
                iconAnchor: [14, 14]
            })
        }).addTo(adminMap).bindPopup(name);
    });
    window.requestAnimationFrame(() => adminMap.invalidateSize());
}

async function updateStationApplication(id, action) {
    if (action === "reject" && !window.confirm("Reject this station partner request?")) return;
    try {
        await EVSathi.request(`/admin/station-operators/${encodeURIComponent(id)}${action === "approve" ? "/approve" : ""}`, {
            method: action === "approve" ? "PUT" : "DELETE"
        });
        await loadAdminDashboard();
    } catch (error) {
        setAdminMessage(error.message);
    }
}

function renderAdminDashboard(data) {
    document.getElementById("adminCustomerCount").textContent = data.customerCount;
    document.getElementById("adminStationCount").textContent = data.totalStations;
    document.getElementById("adminActiveStationCount").textContent = data.activeStations;
    document.getElementById("adminInactiveStationCount").textContent = data.inactiveStations;
    document.getElementById("adminBookingCount").textContent = data.totalBookings;
    renderAdminUsers(data.customers);
    renderRecentBookings(data.bookings);
    renderStationApplications(data.stationApplications);
    renderBookingChart(data.bookings);
    renderStationDonut(data.activeStations, data.inactiveStations, data.totalStations);
    renderRevenue(data.totalDeposits, data.totalPayments);
    initializeAdminMap(data.bookings);
}

async function loadAdminDashboard() {
    try {
        const data = await EVSathi.request("/admin/dashboard");
        renderAdminDashboard(data);
        adminLoginPanel.hidden = true;
        adminDashboard.hidden = false;
        adminLogoutButton.hidden = false;
        setAdminMessage("");
    } catch (error) {
        localStorage.removeItem(adminTokenKey);
        adminLoginPanel.hidden = false;
        adminDashboard.hidden = true;
        adminLogoutButton.hidden = true;
        setAdminMessage(error.message);
    }
}

document.getElementById("adminLoginForm").addEventListener("submit", async event => {
    event.preventDefault();
    const button = document.getElementById("adminLoginButton");
    button.disabled = true;
    button.textContent = "Signing in…";
    setAdminMessage("");
    try {
        const result = await EVSathi.request("/auth/admin-login", {
            method: "POST",
            body: JSON.stringify({
                email: document.getElementById("adminEmail").value,
                password: document.getElementById("adminPassword").value
            })
        });
        localStorage.setItem(adminTokenKey, result.token);
        await loadAdminDashboard();
    } catch (error) {
        setAdminMessage(error.message);
    } finally {
        button.disabled = false;
        button.textContent = "Sign in";
    }
});

adminLogoutButton.addEventListener("click", () => {
    localStorage.removeItem(adminTokenKey);
    adminDashboard.hidden = true;
    adminLoginPanel.hidden = false;
    adminLogoutButton.hidden = true;
    setAdminMessage("");
});

document.getElementById("adminMenuButton").addEventListener("click", () => {
    if (window.innerWidth <= 760) {
        adminSidebar.classList.toggle("open");
    } else {
        adminSidebar.classList.toggle("collapsed");
    }
});

document.querySelectorAll(".admin-nav button").forEach(button => {
    button.addEventListener("click", () => {
        document.querySelectorAll(".admin-nav button").forEach(item => item.classList.remove("active"));
        button.classList.add("active");
        const section = button.dataset.adminSection;
        if (section === "users") {
            document.getElementById("adminUsersSection").scrollIntoView({ behavior: "smooth" });
        } else if (section === "bookings" || section === "stations" || section === "wallet") {
            document.querySelector(".admin-grid-secondary").scrollIntoView({ behavior: "smooth" });
        } else {
            window.scrollTo({ top: 0, behavior: "smooth" });
        }
        if (window.innerWidth <= 760) adminSidebar.classList.remove("open");
    });
});

if (localStorage.getItem(adminTokenKey)) {
    loadAdminDashboard();
}
