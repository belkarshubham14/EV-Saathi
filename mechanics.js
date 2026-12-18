"use strict";

const mechanicList = document.getElementById("mechanicList");
const mechanicError = document.getElementById("mechanicsError");
const mechanicNotice = document.getElementById("mechanicsNotice");
const mechanicCount = document.getElementById("mechanicsCount");
const mechanicMap = window.L ? L.map("mechanicsMap").setView([22.5, 79], 5) : null;
let mechanicMarkers = [];
let currentLocationMarker = null;
let userCoordinates = null;
let isUsingLocation = false;

if (mechanicMap) {
    L.tileLayer("https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png", {
        maxZoom: 19,
        attribution: '&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a> contributors'
    }).addTo(mechanicMap);
}

function mechanicCallLink(phone) {
    const digits = String(phone || "").replace(/\D/g, "");
    if (digits.length < 7) return null;
    const link = document.createElement("a");
    link.className = "call-link";
    link.href = `tel:${String(phone || "").replace(/[^\d+]/g, "")}`;
    link.textContent = phone ? `Call ${phone}` : "Call mechanic";
    return link;
}

function mechanicDirectionsLink(mechanic) {
    const latitude = Number(mechanic.latitude);
    const longitude = Number(mechanic.longitude);
    if (!Number.isFinite(latitude) || !Number.isFinite(longitude)) return null;
    const link = document.createElement("a");
    link.className = "call-link";
    link.href = `https://www.google.com/maps/dir/?api=1&destination=${latitude},${longitude}`;
    link.target = "_blank";
    link.rel = "noopener noreferrer";
    link.textContent = "Directions";
    return link;
}

function renderMechanicCards(mechanics) {
    mechanicList.replaceChildren();
    if (!mechanics.length) {
        const empty = document.createElement("p");
        empty.className = "empty-message";
        empty.textContent = "No mechanics found for this location.";
        mechanicList.append(empty);
        mechanicCount.textContent = "0 found";
        return;
    }

    mechanicCount.textContent = `${mechanics.length} ${mechanics.length === 1 ? "mechanic" : "mechanics"}`;
    mechanics.forEach(mechanic => {
        const card = document.createElement("article");
        card.className = "mechanic-card";
        const top = document.createElement("div");
        top.className = "mechanic-card-top";
        const icon = document.createElement("span");
        icon.className = "mechanic-card-icon";
        icon.setAttribute("aria-hidden", "true");
        icon.textContent = "⚡";
        const identity = document.createElement("div");
        const name = document.createElement("h3");
        name.textContent = mechanic.name || "EV mechanic";
        const area = document.createElement("p");
        area.textContent = mechanic.city || "Pune";
        identity.append(name, area);
        top.append(icon, identity);
        const services = document.createElement("p");
        services.className = "mechanic-card-services";
        services.textContent = `Services: ${mechanic.services || "Not listed"}`;
        const fromUser = Number.isFinite(Number(mechanic.distanceKm));
        const details = [];
        if (fromUser) {
            const distance = document.createElement("p");
            distance.className = "mechanic-distance";
            distance.textContent = `${Number(mechanic.distanceKm).toFixed(1)} km from your location`;
            details.push(distance);
        }
        const actions = document.createElement("div");
        actions.className = "mechanic-card-actions";
        const call = mechanicCallLink(mechanic.phone);
        if (call) actions.append(call);
        const directions = mechanicDirectionsLink(mechanic);
        if (directions) actions.append(directions);
        card.append(top, ...details, services, actions);
        mechanicList.append(card);
    });
}

function renderMechanicMarkers(mechanics) {
    if (!mechanicMap) return;
    mechanicMarkers.forEach(marker => mechanicMap.removeLayer(marker));
    mechanicMarkers = [];

    mechanics.forEach(mechanic => {
        const latitude = Number(mechanic.latitude);
        const longitude = Number(mechanic.longitude);
        if (!Number.isFinite(latitude) || !Number.isFinite(longitude)) return;
        const marker = L.marker([latitude, longitude], {
            icon: L.divIcon({
                className: "mechanic-map-marker",
                html: "<span><i>⚡</i></span>",
                iconSize: [32, 38],
                iconAnchor: [16, 36],
                popupAnchor: [0, -34]
            })
        }).addTo(mechanicMap);
        const popup = document.createElement("div");
        const name = document.createElement("strong");
        name.textContent = mechanic.name || "EV mechanic";
        const actions = document.createElement("div");
        actions.className = "mechanic-card-actions";
        const call = mechanicCallLink(mechanic.phone);
        if (call) actions.append(call);
        const directions = mechanicDirectionsLink(mechanic);
        if (directions) actions.append(directions);
        popup.append(name, actions);
        marker.bindPopup(popup);
        mechanicMarkers.push(marker);
    });

    if (mechanicMarkers.length || currentLocationMarker) {
        const points = mechanicMarkers.map(marker => marker.getLatLng());
        if (currentLocationMarker) points.push(currentLocationMarker.getLatLng());
        if (points.length === 1) mechanicMap.setView(points[0], 12);
        else mechanicMap.fitBounds(L.latLngBounds(points), { padding: [35, 35], maxZoom: 14 });
    }
}

async function loadMechanics() {
    mechanicError.hidden = true;
    mechanicList.innerHTML = '<p class="loading-message">Finding local EV mechanics…</p>';
    mechanicCount.textContent = "Searching…";
    const city = document.getElementById("mechanicsCity").value.trim();
    const path = isUsingLocation && userCoordinates
        ? `/mechanics/nearby?lat=${encodeURIComponent(userCoordinates[0])}&lng=${encodeURIComponent(userCoordinates[1])}`
        : city ? `/mechanics?city=${encodeURIComponent(city)}` : "/mechanics";

    try {
        const mechanics = await EVSathi.request(path);
        renderMechanicCards(mechanics);
        renderMechanicMarkers(mechanics);
    } catch (error) {
        mechanicList.replaceChildren();
        mechanicCount.textContent = "";
        mechanicError.hidden = false;
        mechanicError.textContent = error.message;
    }
}

document.getElementById("mechanicsSearchForm").addEventListener("submit", event => {
    event.preventDefault();
    isUsingLocation = false;
    loadMechanics();
});

document.getElementById("useLocationButton").addEventListener("click", () => {
    if (!navigator.geolocation) {
        mechanicNotice.className = "booking-notice error";
        mechanicNotice.textContent = "Location is not supported by this browser.";
        return;
    }

    const button = document.getElementById("useLocationButton");
    button.disabled = true;
    button.textContent = "Finding your location…";
    navigator.geolocation.getCurrentPosition(position => {
        const coordinates = [position.coords.latitude, position.coords.longitude];
        userCoordinates = coordinates;
        if (mechanicMap) {
            if (currentLocationMarker) mechanicMap.removeLayer(currentLocationMarker);
            currentLocationMarker = L.circleMarker(coordinates, {
                radius: 8, color: "#fff", fillColor: "#2673d9", fillOpacity: 1, weight: 3
            }).addTo(mechanicMap).bindPopup("Your location");
            mechanicMap.setView(coordinates, 12);
        }
        isUsingLocation = true;
        mechanicNotice.className = "booking-notice";
        mechanicNotice.textContent = "Showing mechanics nearest to your location.";
        loadMechanics();
        button.disabled = false;
        button.textContent = "◎ Use my location";
    }, error => {
        mechanicNotice.className = "booking-notice error";
        mechanicNotice.textContent = error.code === error.PERMISSION_DENIED
            ? "Location permission was denied. Search by city instead."
            : "Could not determine your location. Please try again.";
        button.disabled = false;
        button.textContent = "◎ Use my location";
    }, { enableHighAccuracy: true, timeout: 10000, maximumAge: 60000 });
});

if (new URLSearchParams(window.location.search).has("emergency")) {
    document.getElementById("mechanicsHeading").textContent = "Emergency EV support near you";
    document.getElementById("mechanicsIntro").textContent = "Search for nearby EV repair, battery, and towing support, or use your location to find the closest help.";
}

initializeSharedNavigation();
loadMechanics();
