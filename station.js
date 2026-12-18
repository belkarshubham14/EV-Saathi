"use strict";

const slotLabels = Array.from({ length: 24 }, (_, hour) => {
    const period = hour < 12 ? "AM" : "PM";
    const displayHour = hour % 12 || 12;
    return `${displayHour}:00 ${period}`;
});
const stationId = new URLSearchParams(window.location.search).get("id");
let currentStation = null;
let selectedSlot = "";
let bookedSlots = new Set();
let stationMap = null;
let stationMarker = null;
let walletBalance = null;

const stationDate = document.getElementById("bookingDate");
const slotGrid = document.getElementById("slotGrid");
const bookingNotice = document.getElementById("bookingNotice");
const bookButton = document.getElementById("bookSlotButton");
const chargingUnits = document.getElementById("chargingUnits");
const customChargingUnits = document.getElementById("customChargingUnits");
const walletBalanceElement = document.getElementById("stationWalletBalance");
const selectedAmountElement = document.getElementById("stationSelectedAmount");
const remainingBalanceElement = document.getElementById("stationRemainingBalance");
const addMoneyButton = document.getElementById("stationAddMoneyButton");

function rupees(amount) {
    return new Intl.NumberFormat("en-IN", {
        style: "currency",
        currency: "INR",
        minimumFractionDigits: 2
    }).format(amount);
}

function selectedUnits() {
    const custom = customChargingUnits.value.trim();
    const value = custom ? Number(custom) : Number(chargingUnits.value);
    return Number.isFinite(value) && value > 0 ? value : null;
}

function updatePaymentSummary() {
    const units = selectedUnits();
    const amount = units && currentStation
        ? (units * Number(currentStation.pricePerKwh)).toFixed(2)
        : null;
    selectedAmountElement.textContent = amount ? rupees(Number(amount)) : "—";
    if (walletBalance !== null && amount) {
        const remaining = walletBalance - Number(amount);
        remainingBalanceElement.textContent = rupees(Math.max(0, remaining));
        addMoneyButton.hidden = remaining >= 0;
    } else {
        remainingBalanceElement.textContent = "—";
        addMoneyButton.hidden = true;
    }
    return amount ? { units, amount: Number(amount) } : null;
}

async function loadWalletBalance() {
    if (!EVSathi.isSignedIn()) {
        walletBalance = null;
        walletBalanceElement.textContent = "Sign in to view";
        updatePaymentSummary();
        return;
    }
    try {
        const wallet = await EVSathi.request("/wallet");
        walletBalance = Number(wallet.balance);
        walletBalanceElement.textContent = rupees(walletBalance);
        updatePaymentSummary();
    } catch (error) {
        walletBalance = null;
        walletBalanceElement.textContent = "Unavailable";
        bookingNotice.className = "booking-notice error";
        bookingNotice.textContent = error.message;
    }
}

function localDateString(date) {
    const local = new Date(date.getTime() - date.getTimezoneOffset() * 60000);
    return local.toISOString().slice(0, 10);
}

function todaySlotIsPast(slot) {
    if (stationDate.value !== localDateString(new Date())) return false;
    const match = slot.match(/^(\d+):(\d+) (AM|PM)$/);
    if (!match) return false;
    let hours = Number(match[1]) % 12;
    if (match[3] === "PM") hours += 12;
    const slotDate = new Date();
    slotDate.setHours(hours, Number(match[2]), 0, 0);
    return slotDate <= new Date();
}

function renderSlots() {
    slotGrid.replaceChildren();
    slotLabels.forEach(slot => {
        const button = document.createElement("button");
        button.type = "button";
        button.className = `slot-button${selectedSlot === slot ? " selected" : ""}`;
        button.textContent = slot;
        const unavailable = bookedSlots.has(slot) || todaySlotIsPast(slot)
            || (currentStation && Number(currentStation.availableChargers) <= 0);
        button.disabled = unavailable;
        button.setAttribute("aria-pressed", String(selectedSlot === slot));
        if (unavailable) button.title = bookedSlots.has(slot) ? "This slot is already booked" : "This slot is not available";
        button.addEventListener("click", () => {
            selectedSlot = slot;
            bookingNotice.textContent = "";
            renderSlots();
        });
        slotGrid.append(button);
    });
}

function initializeMiniMap(station) {
    const latitude = Number(station.latitude);
    const longitude = Number(station.longitude);
    if (!window.L || !Number.isFinite(latitude) || !Number.isFinite(longitude)) return;
    if (!stationMap) {
        stationMap = L.map("stationMiniMap", { scrollWheelZoom: false }).setView([latitude, longitude], 15);
        L.tileLayer("https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png", {
            maxZoom: 19,
            attribution: '&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a> contributors'
        }).addTo(stationMap);
    }
    if (stationMarker) stationMap.removeLayer(stationMarker);
    stationMarker = L.marker([latitude, longitude]).addTo(stationMap)
        .bindPopup(station.name || "Charging station").openPopup();
}

function renderStation(station) {
    currentStation = station;
    const badge = document.getElementById("stationType");
    badge.textContent = station.chargerType || "Charger not specified";
    badge.className = `charger-badge ${String(station.chargerType || "").toLowerCase().includes("fast") ? "fast" : "normal"}`;
    document.getElementById("stationName").textContent = station.name || "EV charging station";
    document.getElementById("stationAddress").textContent = `${station.address || "Address not provided"} · ${station.city || ""}`;
    document.getElementById("stationPrice").textContent = `₹${Number(station.pricePerKwh).toFixed(2)} / kWh`;
    document.getElementById("stationHours").textContent = station.openingHours || "Not provided";
    document.getElementById("stationAvailability").textContent =
        Number.isFinite(Number(station.availableChargers)) ? String(station.availableChargers) : "Not reported";
    document.getElementById("stationWaiting").textContent =
        Number.isFinite(Number(station.waitingTime)) ? `${station.waitingTime} min` : "Not reported";
    bookButton.disabled = Number(station.availableChargers) <= 0;
    if (bookButton.disabled) bookingNotice.textContent = "This station currently has no available chargers.";
    initializeMiniMap(station);
    renderSlots();
    updatePaymentSummary();
}

async function loadBookedSlots() {
    if (!currentStation || !stationDate.value) return;
    selectedSlot = "";
    bookingNotice.textContent = "";
    try {
        const date = encodeURIComponent(stationDate.value);
        const result = await EVSathi.request(`/bookings/slots?stationId=${currentStation.id}&date=${date}`);
        bookedSlots = new Set(result.bookedSlots || []);
        renderSlots();
    } catch (error) {
        bookingNotice.className = "booking-notice error";
        bookingNotice.textContent = error.message;
    }
}

async function loadStation() {
    if (!stationId) {
        document.getElementById("stationLoadError").textContent = "A station ID is required. Return to Find Stations and choose a station.";
        bookButton.disabled = true;
        return;
    }
    try {
        const station = await EVSathi.request(`/stations/${encodeURIComponent(stationId)}`);
        document.getElementById("stationLoadError").textContent = "";
        renderStation(station);
        await loadBookedSlots();
    } catch (error) {
        document.getElementById("stationLoadError").textContent = error.message;
        bookButton.disabled = true;
    }
}

async function bookSelectedSlot() {
    bookingNotice.className = "booking-notice";
    if (!EVSathi.isSignedIn()) {
        document.getElementById("loginRequired").hidden = false;
        bookingNotice.className = "booking-notice error";
        bookingNotice.textContent = "Please log in before booking a charging slot.";
        return;
    }
    if (!currentStation || !selectedSlot) {
        bookingNotice.className = "booking-notice error";
        bookingNotice.textContent = "Choose an available time slot first.";
        return;
    }
    const vehicle = document.getElementById("vehicleModel").value.trim();
    if (!vehicle) {
        bookingNotice.className = "booking-notice error";
        bookingNotice.textContent = "Enter your vehicle model to continue.";
        document.getElementById("vehicleModel").focus();
        return;
    }
    const payment = updatePaymentSummary();
    if (!payment || payment.units > 1000) {
        bookingNotice.className = "booking-notice error";
        bookingNotice.textContent = "Enter valid charging units before payment.";
        return;
    }
    if (walletBalance === null) {
        await loadWalletBalance();
    }
    if (walletBalance === null) {
        document.getElementById("loginRequired").hidden = false;
        bookingNotice.className = "booking-notice error";
        bookingNotice.textContent = "Please log in to pay from your EV Saathi Wallet.";
        return;
    }
    if (walletBalance < payment.amount) {
        addMoneyButton.hidden = false;
        remainingBalanceElement.textContent = rupees(walletBalance);
        bookingNotice.className = "booking-notice error";
        bookingNotice.textContent =
            `Insufficient wallet balance. ${rupees(payment.amount)} is required; only ${rupees(walletBalance)} is available.`;
        return;
    }

    bookButton.disabled = true;
    bookButton.textContent = "Processing payment…";
    const idempotencyKey = `booking-${currentStation.id}-${stationDate.value}-${selectedSlot.replace(/\W/g, "")}-${payment.units}`
        .replace(/[^A-Za-z0-9._:-]/g, "-");
    try {
        const result = await EVSathi.request("/bookings", {
            method: "POST",
            headers: { "Idempotency-Key": idempotencyKey },
            body: JSON.stringify({
                stationId: String(currentStation.id),
                date: stationDate.value,
                slot: selectedSlot,
                vehicle,
                chargingUnits: payment.units
            })
        });
        const confirmation = `Payment successful — ₹${Number(result.amountPaid).toFixed(2)} paid. Booking confirmed — booking #${result.id}.`;
        selectedSlot = "";
        await loadStation();
        await loadWalletBalance();
        bookingNotice.className = "booking-notice success";
        bookingNotice.textContent = confirmation;
        const verifyLink = document.createElement("a");
        verifyLink.href = `charge.html?bookingId=${encodeURIComponent(result.id)}`;
        verifyLink.textContent = " Continue to Station Verification";
        bookingNotice.append(verifyLink);
    } catch (error) {
        bookingNotice.className = "booking-notice error";
        bookingNotice.textContent = error.message;
        await loadBookedSlots();
    } finally {
        bookButton.disabled = currentStation && Number(currentStation.availableChargers) <= 0;
        bookButton.textContent = "Pay from Wallet";
    }
}

const localToday = localDateString(new Date());
stationDate.min = localToday;
stationDate.value = localToday;
stationDate.addEventListener("change", loadBookedSlots);
chargingUnits.addEventListener("change", () => {
    customChargingUnits.value = "";
    updatePaymentSummary();
});
customChargingUnits.addEventListener("input", updatePaymentSummary);
bookButton.addEventListener("click", bookSelectedSlot);
document.getElementById("loginLink").href =
    `login.html?redirect=${encodeURIComponent(`station.html?id=${stationId || ""}`)}`;
initializeSharedNavigation();
loadWalletBalance();
loadStation();
