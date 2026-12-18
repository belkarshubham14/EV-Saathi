"use strict";

const bookingRows = document.getElementById("bookingRows");
const bookingsError = document.getElementById("bookingsError");
const bookingPageMessage = document.getElementById("bookingPageMessage");
const bookingTableWrap = document.getElementById("bookingTableWrap");
const bookingCount = document.getElementById("bookingCount");
const bookingsLocationButton = document.getElementById("bookingsLocationButton");
const bookingsLocationNotice = document.getElementById("bookingsLocationNotice");
let loadedBookings = [];
let currentCoordinates = null;

function isUpcoming(booking) {
    const now = new Date();
    const date = String(booking.date || "");
    const today = new Date(now.getTime() - now.getTimezoneOffset() * 60000).toISOString().slice(0, 10);
    if (date > today) return true;
    if (date < today) return false;
    const match = String(booking.slot || "").match(/^(\d+):(\d+) (AM|PM)$/);
    if (!match) return false;
    let hours = Number(match[1]) % 12;
    if (match[3] === "PM") hours += 12;
    const slot = new Date();
    slot.setHours(hours, Number(match[2]), 0, 0);
    return slot > now;
}

function statusBadge(status) {
    const normalized = String(status || "").toLowerCase();
    const className = normalized === "confirmed" || normalized === "success" ? "confirmed"
        : normalized === "completed" ? "completed"
            : normalized === "payment_pending" ? "cancelled" : "cancelled";
    const badge = document.createElement("span");
    badge.className = `status-badge ${className}`;
    badge.textContent = status || "Unknown";
    return badge;
}

function renderBookings(bookings) {
    bookingRows.replaceChildren();
    bookingCount.textContent = `${bookings.length} ${bookings.length === 1 ? "booking" : "bookings"}`;
    if (!bookings.length) {
        const row = document.createElement("tr");
        const cell = document.createElement("td");
        cell.className = "empty-bookings";
        cell.colSpan = 11;
        cell.textContent = "You have no bookings yet. Choose a station to book your first slot.";
        row.append(cell);
        bookingRows.append(row);
        return;
    }

    bookings.forEach(booking => {
        const row = document.createElement("tr");
        row.className = "booking-row";
        [
            ["Booking ID", `#${booking.id}`],
            ["Station", booking.stationName],
            ["City", booking.city],
            ["Date", booking.date],
            ["Slot", booking.slot],
            ["Vehicle", booking.vehicle],
            ["Units", booking.chargingUnits ? `${Number(booking.chargingUnits).toFixed(2)} kWh` : "—"],
            ["Amount", booking.amountPaid ? `₹${Number(booking.amountPaid).toFixed(2)}` : "—"]
        ].forEach(([label, value]) => {
            const cell = document.createElement("td");
            const cellLabel = document.createElement("span");
            cellLabel.className = "booking-cell-label";
            cellLabel.textContent = label;
            const cellValue = document.createElement("span");
            cellValue.className = "booking-cell-value";
            cellValue.textContent = value || "—";
            cell.append(cellLabel, cellValue);
            row.append(cell);
        });

        const paymentCell = document.createElement("td");
        const paymentLabel = document.createElement("span");
        paymentLabel.className = "booking-cell-label";
        paymentLabel.textContent = "Payment";
        paymentCell.append(paymentLabel);
        paymentCell.append(statusBadge(booking.paymentStatus || "NOT_REQUIRED"));
        row.append(paymentCell);

        const statusCell = document.createElement("td");
        const statusLabel = document.createElement("span");
        statusLabel.className = "booking-cell-label";
        statusLabel.textContent = "Status";
        statusCell.append(statusLabel);
        statusCell.append(statusBadge(booking.status));
        row.append(statusCell);

        const actionCell = document.createElement("td");
        const actionLabel = document.createElement("span");
        actionLabel.className = "booking-cell-label";
        actionLabel.textContent = "Action";
        actionCell.append(actionLabel);
        const actions = document.createElement("div");
        actions.className = "booking-actions";
        const latitude = Number(booking.latitude);
        const longitude = Number(booking.longitude);
        if (Number.isFinite(latitude) && Number.isFinite(longitude)) {
            const directions = document.createElement("a");
            directions.className = "booking-directions";
            directions.href = `https://www.google.com/maps/dir/?api=1${currentCoordinates
                ? `&origin=${currentCoordinates[0]},${currentCoordinates[1]}`
                : ""}&destination=${latitude},${longitude}`;
            directions.target = "_blank";
            directions.rel = "noopener noreferrer";
            directions.textContent = "Directions";
            actions.append(directions);
        }
        if (String(booking.status).toUpperCase() === "CONFIRMED" && isUpcoming(booking)) {
            const verify = document.createElement("a");
            verify.className = "booking-directions";
            verify.href = `charging.html?bookingId=${encodeURIComponent(booking.id)}`;
            verify.textContent = "Verify & Charge";
            actions.append(verify);
            const cancel = document.createElement("button");
            cancel.className = "cancel-button";
            cancel.type = "button";
            cancel.textContent = "Cancel";
            cancel.addEventListener("click", () => cancelBooking(booking.id));
            actions.append(cancel);
        }
        actionCell.append(actions);
        row.append(actionCell);
        bookingRows.append(row);
    });
}

async function loadBookings() {
    bookingsError.hidden = true;
    if (!EVSathi.isSignedIn()) {
        document.getElementById("bookingsHeading").hidden = true;
        bookingPageMessage.hidden = false;
        bookingTableWrap.hidden = false;
        bookingCount.hidden = true;
        bookingPageMessage.replaceChildren();
        const icon = document.createElement("span");
        icon.className = "bookings-login-icon";
        icon.setAttribute("aria-hidden", "true");
        icon.textContent = "▦";
        const message = document.createElement("strong");
        message.textContent = "Please log in to view your bookings";
        bookingPageMessage.append(icon, message);
        bookingRows.replaceChildren();
        bookingsLocationButton.disabled = true;
        return;
    }

    bookingPageMessage.hidden = true;
    document.getElementById("bookingsHeading").hidden = false;
    bookingTableWrap.hidden = false;
    bookingCount.hidden = false;
    bookingsLocationButton.disabled = false;
    bookingCount.textContent = "Loading…";
    try {
        const bookings = await EVSathi.request("/bookings/my");
        loadedBookings = bookings;
        renderBookings(bookings);
    } catch (error) {
        bookingRows.replaceChildren();
        bookingCount.textContent = "Unavailable";
        bookingsError.hidden = false;
        bookingsError.textContent = error.message;
    }
}

bookingsLocationButton.addEventListener("click", () => {
    bookingsLocationNotice.className = "booking-location-notice";
    if (!navigator.geolocation) {
        bookingsLocationNotice.classList.add("error");
        bookingsLocationNotice.textContent = "Location is not supported by this browser.";
        return;
    }

    bookingsLocationButton.disabled = true;
    bookingsLocationButton.textContent = "Finding your location…";
    navigator.geolocation.getCurrentPosition(position => {
        currentCoordinates = [position.coords.latitude, position.coords.longitude];
        bookingsLocationNotice.textContent = "Current location ready. Directions now start from your location.";
        renderBookings(loadedBookings);
        bookingsLocationButton.disabled = false;
        bookingsLocationButton.textContent = "◎ Location ready";
    }, error => {
        bookingsLocationNotice.classList.add("error");
        bookingsLocationNotice.textContent = error.code === error.PERMISSION_DENIED
            ? "Location permission was denied. Allow location access and try again."
            : "Could not determine your location. Please try again.";
        bookingsLocationButton.disabled = false;
        bookingsLocationButton.textContent = "◎ Use my location";
    }, { enableHighAccuracy: true, timeout: 10000, maximumAge: 60000 });
});

async function cancelBooking(id) {
    if (!window.confirm("Cancel this charging slot?")) return;
    try {
        const result = await EVSathi.request(`/bookings/${encodeURIComponent(id)}/cancel`, { method: "PUT" });
        if (Number(result.refundAmount) > 0) {
            bookingsLocationNotice.className = "booking-location-notice";
            bookingsLocationNotice.textContent =
                `Booking cancelled. ₹${Number(result.refundAmount).toFixed(2)} refunded to your wallet.`;
        }
        await loadBookings();
    } catch (error) {
        bookingsError.hidden = false;
        bookingsError.textContent = error.message;
    }
}

initializeSharedNavigation();
loadBookings();
