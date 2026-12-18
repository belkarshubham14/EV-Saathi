"use strict";

const stationState = {
    all: [],
    filter: "all",
    map: null,
    markers: [],
    userLocationMarker: null,
    userCoordinates: null,
    routeLayer: null,
    routeController: null,
    routeRequestId: 0,
    layers: null,
    activeLayer: "street"
};

const stationElements = {
    searchForm: document.getElementById("stationSearchForm"),
    cityInput: document.getElementById("stationCity"),
    results: document.getElementById("stationResults"),
    error: document.getElementById("stationError"),
    count: document.getElementById("stationCount"),
    cityIndicator: document.getElementById("stationCityIndicator"),
    locationButton: document.getElementById("stationLocationButton"),
    layerButton: document.getElementById("stationLayerButton"),
    notice: document.getElementById("stationNotice")
};

function initStationMap() {
    if (!window.L) {
        stationElements.notice.className = "booking-notice station-notice error";
        stationElements.notice.textContent = "The map could not load. Check your internet connection and refresh.";
        return;
    }

    stationState.map = L.map("stationMap").setView([22.5, 79], 5);
    stationState.layers = {
        street: L.tileLayer("https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png", {
            maxZoom: 19,
            attribution: '&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a> contributors'
        }),
        satellite: L.tileLayer("https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/{z}/{y}/{x}", {
            maxZoom: 19,
            attribution: '&copy; Esri, Maxar, Earthstar Geographics'
        })
    };
    stationState.layers.street.addTo(stationState.map);
}

function toggleStationMapLayer() {
    if (!stationState.map || !stationState.layers) return;
    const nextLayer = stationState.activeLayer === "street" ? "satellite" : "street";
    stationState.map.removeLayer(stationState.layers[stationState.activeLayer]);
    stationState.layers[nextLayer].addTo(stationState.map);
    stationState.activeLayer = nextLayer;
    const nextLabel = nextLayer === "street" ? "Switch to satellite map" : "Switch to street map";
    stationElements.layerButton.setAttribute("aria-label", nextLabel);
    stationElements.layerButton.setAttribute("aria-pressed", String(nextLayer === "satellite"));
}

function createStationPopup(station) {
    const popup = document.createElement("div");
    const title = document.createElement("strong");
    title.textContent = station.name || "EV charging station";
    const type = document.createElement("p");
    type.textContent = station.chargerType || "Charger not specified";
    const price = document.createElement("p");
    const pricePerKwh = Number(station.pricePerKwh);
    price.textContent = Number.isFinite(pricePerKwh)
        ? `₹${pricePerKwh.toFixed(2)} / kWh`
        : "Price not provided";
    const actions = document.createElement("div");
    actions.className = "station-popup-actions";
    actions.append(createStationDetailsLink(station));

    const latitude = Number(station.latitude);
    const longitude = Number(station.longitude);
    if (Number.isFinite(latitude) && Number.isFinite(longitude)) {
        actions.append(createRouteButton(station), createDirectionsLink(station));
    }

    popup.append(title, type, price, actions);
    return popup;
}

function createStationDetailsLink(station) {
    const link = document.createElement("a");
    link.className = "button";
    link.textContent = "View Details";
    link.href = `station.html?id=${encodeURIComponent(station.id)}`;
    return link;
}

function createDirectionsLink(station) {
    const latitude = Number(station.latitude);
    const longitude = Number(station.longitude);
    const directions = document.createElement("a");
    directions.className = "station-directions";
    directions.href = `https://www.google.com/maps/dir/?api=1&destination=${latitude},${longitude}`;
    directions.target = "_blank";
    directions.rel = "noopener noreferrer";
    directions.textContent = "Open directions";
    return directions;
}

function createRouteButton(station) {
    const button = document.createElement("button");
    button.className = "station-route-button";
    button.type = "button";
    button.textContent = "Show route";
    button.addEventListener("click", () => showRouteToStation(station));
    return button;
}

function renderStationList(stations) {
    stationElements.results.replaceChildren();
    stationElements.count.textContent = `${stations.length} ${stations.length === 1 ? "station" : "stations"}`;
    if (!stations.length) {
        const empty = document.createElement("p");
        empty.className = "empty-message";
        empty.textContent = "No stations match your search. Try another city or filter.";
        stationElements.results.append(empty);
        return;
    }

    stations.forEach(station => {
        const card = document.createElement("article");
        card.className = "station-list-item";
        const icon = document.createElement("span");
        icon.className = "station-card-icon";
        icon.setAttribute("aria-hidden", "true");
        icon.textContent = "⚡";
        const content = document.createElement("div");
        content.className = "station-list-item-content";
        const cardTop = document.createElement("div");
        cardTop.className = "station-list-item-top";
        const badge = document.createElement("span");
        badge.className = `charger-badge ${String(station.chargerType).toLowerCase().includes("fast") ? "fast" : "normal"}`;
        badge.textContent = station.chargerType || "Charger not specified";
        cardTop.append(badge);
        const name = document.createElement("h3");
        name.textContent = station.name || "EV charging station";
        const city = document.createElement("p");
        city.className = "station-list-location";
        city.textContent = station.city || "Location not provided";
        const address = document.createElement("p");
        address.className = "station-list-address";
        address.textContent = station.address || "Address not provided";
        const price = document.createElement("div");
        price.className = "station-list-price";
        const priceLabel = document.createElement("span");
        priceLabel.textContent = "Charging rate";
        const priceValue = document.createElement("strong");
        const pricePerKwh = Number(station.pricePerKwh);
        priceValue.textContent = Number.isFinite(pricePerKwh)
            ? `₹${pricePerKwh.toFixed(2)} / kWh`
            : "Price not provided";
        price.append(priceLabel, priceValue);
        const details = document.createElement("a");
        details.className = "button button-outline";
        details.href = `station.html?id=${encodeURIComponent(station.id)}`;
        details.textContent = "View Details  →";
        const actions = document.createElement("div");
        actions.className = "station-list-actions";
        actions.append(details);
        if (Number.isFinite(Number(station.latitude)) && Number.isFinite(Number(station.longitude))) {
            actions.append(createRouteButton(station), createDirectionsLink(station));
        }
        content.append(cardTop, name, city, address, price, actions);
        card.append(icon, content);
        stationElements.results.append(card);
    });
}

function renderStationMarkers(stations) {
    if (!stationState.map) return;
    stationState.markers.forEach(marker => stationState.map.removeLayer(marker));
    stationState.markers = [];

    stations.forEach(station => {
        const latitude = Number(station.latitude);
        const longitude = Number(station.longitude);
        if (!Number.isFinite(latitude) || !Number.isFinite(longitude)) return;
        const marker = L.marker([latitude, longitude], {
            icon: L.divIcon({
                className: "station-map-marker",
                html: "<span><i>⚡</i></span>",
                iconSize: [36, 42],
                iconAnchor: [18, 40],
                popupAnchor: [0, -38]
            })
        }).addTo(stationState.map);
        marker.bindPopup(createStationPopup(station));
        stationState.markers.push(marker);
    });

    const points = stationState.markers.map(marker => marker.getLatLng());
    if (stationState.userLocationMarker) points.push(stationState.userLocationMarker.getLatLng());
    if (points.length === 1) {
        stationState.map.setView(points[0], 12);
    } else if (points.length > 1) {
        stationState.map.fitBounds(L.latLngBounds(points), { padding: [35, 35], maxZoom: 14 });
    } else {
        stationState.map.setView([22.5, 79], 5);
    }
}

function applyStationFilter() {
    const stations = stationState.all.filter(station => {
        const type = String(station.chargerType || "").toLowerCase();
        return stationState.filter === "all" || type.includes(stationState.filter);
    });
    clearStationRoute();
    renderStationList(stations);
    renderStationMarkers(stations);
}

function clearStationRoute() {
    stationState.routeRequestId += 1;
    if (stationState.routeController) {
        stationState.routeController.abort();
        stationState.routeController = null;
    }
    if (stationState.routeLayer && stationState.map) {
        stationState.map.removeLayer(stationState.routeLayer);
        stationState.routeLayer = null;
    }
}

function setStationNotice(message, type = "") {
    stationElements.notice.className = `booking-notice station-notice${type ? ` ${type}` : ""}`;
    stationElements.notice.textContent = message;
}

function requestStationLocation(onSuccess) {
    if (!navigator.geolocation) {
        setStationNotice("Location is not supported by this browser.", "error");
        return;
    }

    stationElements.locationButton.disabled = true;
    stationElements.locationButton.setAttribute("aria-label", "Finding your location");
    stationElements.locationButton.title = "Finding your location";
    navigator.geolocation.getCurrentPosition(position => {
        const coordinates = [position.coords.latitude, position.coords.longitude];
        stationState.userCoordinates = coordinates;
        if (stationState.userLocationMarker) stationState.map.removeLayer(stationState.userLocationMarker);
        stationState.userLocationMarker = L.circleMarker(coordinates, {
            radius: 8, color: "#fff", fillColor: "#2673d9", fillOpacity: 1, weight: 3
        }).addTo(stationState.map).bindPopup("Your location");
        stationElements.locationButton.disabled = false;
        stationElements.locationButton.setAttribute("aria-label", "Use my location");
        stationElements.locationButton.title = "Use my location";

        if (onSuccess) {
            onSuccess(coordinates);
            return;
        }
        const points = stationState.markers.map(marker => marker.getLatLng());
        points.push(stationState.userLocationMarker.getLatLng());
        stationState.map.fitBounds(L.latLngBounds(points), { padding: [35, 35], maxZoom: 14 });
        setStationNotice("Your location is shown on the map.", "success");
    }, error => {
        setStationNotice(error.code === error.PERMISSION_DENIED
            ? "Location permission was denied. Allow location access to show a route."
            : "Could not determine your location. Please try again.", "error");
        stationElements.locationButton.disabled = false;
        stationElements.locationButton.setAttribute("aria-label", "Use my location");
        stationElements.locationButton.title = "Use my location";
    }, { enableHighAccuracy: true, timeout: 10000, maximumAge: 60000 });
}

async function showRouteToStation(station) {
    if (!stationState.map) {
        setStationNotice("The map is unavailable. Refresh the page and try again.", "error");
        return;
    }
    const destination = [Number(station.latitude), Number(station.longitude)];
    if (!destination.every(Number.isFinite)) {
        setStationNotice("This station does not have map coordinates.", "error");
        return;
    }
    if (!stationState.userCoordinates) {
        setStationNotice("Allow location access to find a route to this station.");
        requestStationLocation(() => showRouteToStation(station));
        return;
    }

    clearStationRoute();
    const requestId = stationState.routeRequestId;
    const controller = new AbortController();
    stationState.routeController = controller;
    setStationNotice("Finding the driving route…");

    const [originLatitude, originLongitude] = stationState.userCoordinates;
    const [destinationLatitude, destinationLongitude] = destination;
    const url = `https://router.project-osrm.org/route/v1/driving/${originLongitude},${originLatitude};${destinationLongitude},${destinationLatitude}?overview=full&geometries=geojson`;
    try {
        const response = await fetch(url, { signal: controller.signal });
        if (!response.ok) throw new Error("The route service is temporarily unavailable.");
        const result = await response.json();
        const route = result.routes && result.routes[0];
        if (result.code !== "Ok" || !route || !route.geometry) {
            throw new Error("No driving route was found for this location and station.");
        }
        if (requestId !== stationState.routeRequestId) return;

        stationState.routeLayer = L.geoJSON(route.geometry, {
            style: { color: "#16834a", weight: 6, opacity: .88 }
        }).addTo(stationState.map);
        stationState.map.fitBounds(stationState.routeLayer.getBounds(), { padding: [42, 42], maxZoom: 15 });
        const distanceKm = (route.distance / 1000).toFixed(1);
        const durationMinutes = Math.max(1, Math.round(route.duration / 60));
        setStationNotice(`Route to ${station.name || "station"}: ${distanceKm} km · about ${durationMinutes} min by car.`, "success");
    } catch (error) {
        if (error.name === "AbortError") return;
        setStationNotice(error.message || "Could not calculate a route. Try opening directions instead.", "error");
    } finally {
        if (requestId === stationState.routeRequestId) stationState.routeController = null;
    }
}

async function loadStationData(city) {
    clearStationRoute();
    stationElements.error.hidden = true;
    stationElements.results.innerHTML = '<p class="loading-message">Loading stations…</p>';
    stationElements.count.textContent = "Searching…";
    const query = city.trim();
    stationElements.cityIndicator.textContent = query || "Pune";
    stationElements.cityInput.value = "";
    const path = query ? `/stations?city=${encodeURIComponent(query)}` : "/stations";

    try {
        stationState.all = await EVSathi.request(path);
        applyStationFilter();
    } catch (error) {
        stationState.all = [];
        stationElements.results.replaceChildren();
        stationElements.count.textContent = "Unavailable";
        stationElements.error.hidden = false;
        stationElements.error.textContent = error.message;
        renderStationMarkers([]);
    }
}

stationElements.searchForm.addEventListener("submit", event => {
    event.preventDefault();
    loadStationData(stationElements.cityInput.value);
});

stationElements.locationButton.addEventListener("click", () => {
    if (!stationState.map) {
        setStationNotice("The map is unavailable. Refresh the page and try again.", "error");
        return;
    }
    requestStationLocation();
});

stationElements.layerButton.addEventListener("click", toggleStationMapLayer);

document.querySelectorAll(".filter-chip").forEach(button => {
    button.addEventListener("click", () => {
        stationState.filter = button.dataset.filter;
        document.querySelectorAll(".filter-chip").forEach(chip => {
            chip.classList.toggle("active", chip === button);
        });
        applyStationFilter();
    });
});

const initialCity = new URLSearchParams(window.location.search).get("city") || "Pune";
initStationMap();
loadStationData(initialCity);
