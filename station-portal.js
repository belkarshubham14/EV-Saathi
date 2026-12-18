"use strict";

const stationTokenKey = "evsaathiStationToken";
const stationAccess = document.getElementById("stationAccess");
const stationDashboard = document.getElementById("stationOwnerDashboard");
const stationPortalMessage = document.getElementById("stationPortalMessage");
const stationLogoutButton = document.getElementById("stationLogoutButton");
const stationLoginMessage = document.getElementById("stationLoginMessage");
const stationSignupMessage = document.getElementById("stationSignupMessage");
const stationDetailsMessage = document.getElementById("stationDetailsMessage");

function showFormMessage(element, message, isError = false) {
    element.textContent = message;
    element.hidden = !message;
    element.classList.toggle("error", isError);
}

function showPortalMessage(message, isError = false) {
    stationPortalMessage.textContent = message;
    stationPortalMessage.hidden = !message;
    stationPortalMessage.classList.toggle("error", isError);
}

async function loadStationOptions() {
    const select = document.getElementById("stationOwnerStation");
    try {
        const stations = await EVSathi.request("/stations?city=Pune");
        select.replaceChildren(new Option("Select your station", ""));
        stations.forEach(station => {
            const option = new Option(`${station.name} — ${station.city}`, station.id);
            select.append(option);
        });
        if (!stations.length) {
            showFormMessage(stationSignupMessage, "No Pune stations are available for registration.", true);
        }
    } catch (error) {
        select.replaceChildren(new Option("Stations could not be loaded", ""));
        document.getElementById("stationSignupButton").disabled = true;
        showFormMessage(stationSignupMessage, error.message, true);
    }
}

function renderStationBookings(bookings) {
    const rows = document.getElementById("stationBookingRows");
    rows.replaceChildren();
    document.getElementById("stationBookingCount").textContent =
        `${bookings.length} ${bookings.length === 1 ? "booking" : "bookings"}`;
    if (!bookings.length) {
        const row = document.createElement("tr");
        const cell = document.createElement("td");
        cell.className = "empty-bookings";
        cell.colSpan = 7;
        cell.textContent = "No bookings have been made at this station yet.";
        row.append(cell);
        rows.append(row);
        return;
    }

    bookings.forEach(booking => {
        const row = document.createElement("tr");
        [
            booking.customerName,
            booking.customerEmail,
            booking.customerPhone,
            booking.date,
            booking.slot,
            booking.vehicle
        ].forEach(value => {
            const cell = document.createElement("td");
            cell.textContent = value || "—";
            row.append(cell);
        });
        const statusCell = document.createElement("td");
        const badge = document.createElement("span");
        const status = String(booking.status || "UNKNOWN").toLowerCase();
        badge.className = `status-badge ${status === "confirmed" ? "confirmed" : status === "completed" ? "completed" : "cancelled"}`;
        badge.textContent = booking.status || "Unknown";
        statusCell.append(badge);
        row.append(statusCell);
        rows.append(row);
    });
}

function showStationDashboard(data) {
    const station = data.station;
    document.getElementById("managedStationName").textContent = station.name;
    document.getElementById("managedStationCity").textContent = station.city;
    document.getElementById("managedStationNameInput").value = station.name || "";
    document.getElementById("managedStationAddress").value = station.address || "";
    document.getElementById("managedStationPhone").value = station.contactPhone || "";
    document.getElementById("managedChargerType").value = station.chargerType || "Fast Charging";
    document.getElementById("managedPrice").value = station.pricePerKwh;
    document.getElementById("managedHours").value = station.openingHours || "";
    document.getElementById("managedAvailability").value = station.availableChargers;
    renderStationBookings(data.bookings);
    stationAccess.hidden = true;
    stationDashboard.hidden = false;
    stationLogoutButton.hidden = false;
    showPortalMessage("");
}

async function loadStationDashboard() {
    try {
        const data = await EVSathi.request("/station-portal/dashboard");
        showStationDashboard(data);
    } catch (error) {
        localStorage.removeItem(stationTokenKey);
        stationAccess.hidden = false;
        stationDashboard.hidden = true;
        stationLogoutButton.hidden = true;
        showPortalMessage(error.message, true);
    }
}

document.getElementById("stationLoginForm").addEventListener("submit", async event => {
    event.preventDefault();
    const button = document.getElementById("stationLoginButton");
    button.disabled = true;
    button.textContent = "Signing in…";
    showFormMessage(stationLoginMessage, "");
    try {
        const result = await EVSathi.request("/auth/station-login", {
            method: "POST",
            body: JSON.stringify({
                email: document.getElementById("stationLoginEmail").value,
                password: document.getElementById("stationLoginPassword").value
            })
        });
        localStorage.setItem(stationTokenKey, result.token);
        await loadStationDashboard();
    } catch (error) {
        showFormMessage(stationLoginMessage, error.message, true);
    } finally {
        button.disabled = false;
        button.textContent = "Log in";
    }
});

document.getElementById("stationSignupForm").addEventListener("submit", async event => {
    event.preventDefault();
    const button = document.getElementById("stationSignupButton");
    button.disabled = true;
    button.textContent = "Sending request…";
    showFormMessage(stationSignupMessage, "");
    try {
        const result = await EVSathi.request("/auth/station-signup", {
            method: "POST",
            body: JSON.stringify({
                name: document.getElementById("stationOwnerName").value,
                email: document.getElementById("stationOwnerEmail").value,
                phone: document.getElementById("stationOwnerPhone").value,
                password: document.getElementById("stationOwnerPassword").value,
                stationId: document.getElementById("stationOwnerStation").value
            })
        });
        showFormMessage(stationSignupMessage, result.message);
        document.getElementById("stationSignupForm").reset();
    } catch (error) {
        showFormMessage(stationSignupMessage, error.message, true);
    } finally {
        button.disabled = false;
        button.textContent = "Send approval request";
    }
});

document.getElementById("stationDetailsForm").addEventListener("submit", async event => {
    event.preventDefault();
    const button = document.getElementById("saveStationDetails");
    button.disabled = true;
    button.textContent = "Saving…";
    showFormMessage(stationDetailsMessage, "");
    try {
        await EVSathi.request("/station-portal/station", {
            method: "PUT",
            body: JSON.stringify({
                name: document.getElementById("managedStationNameInput").value,
                address: document.getElementById("managedStationAddress").value,
                contactPhone: document.getElementById("managedStationPhone").value,
                chargerType: document.getElementById("managedChargerType").value,
                pricePerKwh: Number(document.getElementById("managedPrice").value),
                openingHours: document.getElementById("managedHours").value,
                availableChargers: Number(document.getElementById("managedAvailability").value)
            })
        });
        showFormMessage(stationDetailsMessage, "Station information saved.");
        await loadStationDashboard();
    } catch (error) {
        showFormMessage(stationDetailsMessage, error.message, true);
    } finally {
        button.disabled = false;
        button.textContent = "Save station information";
    }
});

document.getElementById("refreshStationBookings").addEventListener("click", loadStationDashboard);

stationLogoutButton.addEventListener("click", () => {
    localStorage.removeItem(stationTokenKey);
    stationDashboard.hidden = true;
    stationAccess.hidden = false;
    stationLogoutButton.hidden = true;
    showPortalMessage("");
});

loadStationOptions();
if (localStorage.getItem(stationTokenKey)) loadStationDashboard();
