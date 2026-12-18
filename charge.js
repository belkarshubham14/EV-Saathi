"use strict";

const chargeState = {
    mode: "units",
    target: null,
    walletBalance: null,
    stations: [],
    selectedStation: null,
    userCoordinates: null,
    map: null,
    markers: [],
    userMarker: null,
    layers: null,
    activeLayer: "street",
    reviewed: false,
    routeLayer: null,
    routeController: null,
    routeRequestId: 0,
    routeStation: null,
    phoneVerification: null,
    phoneCountdown: null,
    phoneResendAt: 0,
    phoneOtpPending: false,
    routeDestination: null,
    verifiedBooking: null,
    otpVerified: false,
    chargingStarted: false,
    verificationStarted: false,
    qrScanner: null,
    otpExpiresAt: null,
    otpCountdownTimer: null,
    resendTimer: null,
    chargingSessionId: null
};

const chargeElements = {
    balance: document.getElementById("chargeWalletBalance"),
    walletHint: document.getElementById("chargeWalletHint"),
    targetInput: document.getElementById("chargeTargetInput"),
    targetLabel: document.getElementById("chargeTargetLabel"),
    inputPrefix: document.getElementById("chargeInputPrefix"),
    energyOptions: document.getElementById("chargeEnergyOptions"),
    selectionMessage: document.getElementById("chargeSelectionMessage"),
    searchForm: document.getElementById("chargeSearchForm"),
    cityInput: document.getElementById("chargeCity"),
    stationResults: document.getElementById("chargeStationResults"),
    stationCount: document.getElementById("chargeStationCount"),
    stationError: document.getElementById("chargeStationError"),
    locationButton: document.getElementById("chargeLocationButton"),
    mapStatus: document.getElementById("chargeMapStatus"),
    reviewButton: document.getElementById("reviewChargeButton"),
    reviewEmpty: document.getElementById("chargeReviewEmpty"),
    reviewDetails: document.getElementById("chargeReviewDetails"),
    walletWarning: document.getElementById("chargeWalletWarning"),
    routePreview: document.getElementById("chargeRoutePreview"),
    routeInstruction: document.getElementById("chargeRouteInstruction"),
    routeDetails: document.getElementById("chargeRouteDetails"),
    phoneNumber: document.getElementById("phoneVerificationNumber"),
    smsConsent: document.getElementById("smsNotificationsEnabled"),
    sendPhoneOtpButton: document.getElementById("sendPhoneOtpButton"),
    phoneOtpForm: document.getElementById("phoneOtpForm"),
    phoneOtpCode: document.getElementById("phoneOtpCode"),
    phoneStatus: document.getElementById("phoneVerificationStatus"),
    verificationMessage: document.getElementById("chargeVerificationMessage"),
    bookingId: document.getElementById("chargeBookingId"),
    stationCode: document.getElementById("chargeStationCode"),
    verifyButton: document.getElementById("chargeVerifyButton"),
    qrButton: document.getElementById("chargeQrButton"),
    qrBox: document.getElementById("chargeQrBox"),
    otpCard: document.getElementById("chargeOtpCard"),
    otpValue: document.getElementById("chargeOtpValue"),
    otpCountdown: document.getElementById("chargeOtpCountdown"),
    otpResend: document.getElementById("chargeOtpResend"),
    stationOtpInput: document.getElementById("chargeStationOtpInput"),
    otpVerifyButton: document.getElementById("chargeOtpVerifyButton")
};

function formatChargeRupees(amount) {
    return new Intl.NumberFormat("en-IN", {
        style: "currency",
        currency: "INR",
        minimumFractionDigits: 2
    }).format(amount);
}

function formatDistance(distanceKm) {
    return distanceKm < 1
        ? `${Math.round(distanceKm * 1000)} m away`
        : `${distanceKm.toFixed(1)} km away`;
}

function distanceBetween(latitudeA, longitudeA, latitudeB, longitudeB) {
    const radians = value => value * Math.PI / 180;
    const latitudeDelta = radians(latitudeB - latitudeA);
    const longitudeDelta = radians(longitudeB - longitudeA);
    const haversine = Math.sin(latitudeDelta / 2) ** 2
        + Math.cos(radians(latitudeA)) * Math.cos(radians(latitudeB))
        * Math.sin(longitudeDelta / 2) ** 2;
    return 6371 * 2 * Math.atan2(Math.sqrt(haversine), Math.sqrt(1 - haversine));
}

function numericTarget() {
    const value = Number(chargeElements.targetInput.value);
    if (!Number.isFinite(value) || !chargeElements.targetInput.checkValidity()) return null;
    return value;
}

function updateChargeTarget(value) {
    chargeState.target = value === null ? numericTarget() : Number(value);
    chargeState.reviewed = false;
    chargeElements.selectionMessage.textContent = "";
    updateChargeProgress();
    updateChargeReview();
}

function updateChargeProgress() {
    const steps = document.querySelectorAll("#chargeStepper li");
    const hasTarget = Boolean(chargeState.target);
    const hasStation = Boolean(chargeState.selectedStation);
    const verificationStarted = chargeState.verificationStarted;
    const otpVerified = chargeState.otpVerified;
    const chargingStarted = chargeState.chargingStarted;
    steps.forEach((step, index) => {
        const completed = index === 0
            ? hasTarget
            : index === 1
                ? hasTarget && hasStation
                : index === 2
                    ? chargeState.reviewed
                    : index === 3
                        ? Boolean(chargeState.verifiedBooking)
                        : index === 4
                            ? Boolean(chargeState.otpVerified)
                            : Boolean(chargeState.chargingStarted);
        const active = index === 0
            ? !hasTarget
            : index === 1
                ? hasTarget && !hasStation
                : index === 2
                    ? hasTarget && hasStation && !chargeState.reviewed
                    : index === 3
                        ? chargeState.reviewed && !chargeState.verifiedBooking
                        : index === 4
                            ? verificationStarted && !otpVerified
                            : otpVerified && !chargingStarted;
        step.classList.toggle("completed", completed);
        step.classList.toggle("active", active);
        step.classList.toggle("locked", index > 3 && !completed && !active);
        if (active) step.setAttribute("aria-current", "step");
        else step.removeAttribute("aria-current");
        step.querySelector("span").textContent = completed ? "✓" : `0${index + 1}`;
    });
}

function renderChargeOptions() {
    const values = chargeState.mode === "units" ? [5, 10, 15, 20] : [100, 200, 500, 1000];
    const rate = chargeState.selectedStation ? Number(chargeState.selectedStation.pricePerKwh) : null;
    document.querySelectorAll(".charge-option").forEach((button, index) => {
        const value = values[index];
        button.dataset.value = String(value);
        const label = document.createElement("span");
        label.textContent = chargeState.mode === "units" ? `${value} kWh` : formatChargeRupees(value).replace(".00", "");
        const estimate = document.createElement("small");
        if (!Number.isFinite(rate) || rate <= 0) {
            estimate.textContent = "Choose station";
        } else if (chargeState.mode === "units") {
            estimate.textContent = formatChargeRupees(value * rate).replace(".00", "");
        } else {
            estimate.textContent = `${(value / rate).toFixed(1)} kWh`;
        }
        button.replaceChildren(label, estimate);
    });
}

function setChargeMode(mode) {
    chargeState.mode = mode;
    chargeState.target = null;
    chargeState.reviewed = false;
    chargeElements.targetInput.value = "";
    chargeElements.targetInput.min = mode === "units" ? "0.1" : "0.01";
    chargeElements.targetInput.max = mode === "units" ? "1000" : "100000";
    chargeElements.targetInput.step = mode === "units" ? "0.1" : "0.01";
    chargeElements.targetInput.placeholder = mode === "units" ? "e.g. 10" : "e.g. 200";
    chargeElements.targetLabel.textContent = mode === "units"
        ? "Or enter custom energy (kWh)"
        : "Or enter custom amount (₹)";
    chargeElements.inputPrefix.textContent = mode === "units" ? "kWh" : "₹";
    chargeElements.energyOptions.setAttribute(
        "aria-label",
        mode === "units" ? "Quick energy targets" : "Quick rupee targets");

    document.querySelectorAll(".charge-mode").forEach(button => {
        const selected = button.dataset.mode === mode;
        button.classList.toggle("active", selected);
        button.setAttribute("aria-pressed", String(selected));
    });
    document.querySelectorAll(".charge-option").forEach(button => {
        button.classList.remove("selected");
    });
    renderChargeOptions();
    chargeElements.selectionMessage.textContent = "";
    updateChargeProgress();
    updateChargeReview();
}

function stationDistance(station) {
    if (!chargeState.userCoordinates) return null;
    const latitude = Number(station.latitude);
    const longitude = Number(station.longitude);
    if (!Number.isFinite(latitude) || !Number.isFinite(longitude)) return null;
    return distanceBetween(
        chargeState.userCoordinates[0],
        chargeState.userCoordinates[1],
        latitude,
        longitude);
}

function createStationPopup(station) {
    const popup = document.createElement("div");
    popup.className = "charge-popup";
    const name = document.createElement("strong");
    name.textContent = station.name || "EV charging station";
    const rate = document.createElement("p");
    rate.textContent = Number.isFinite(Number(station.pricePerKwh))
        ? `${formatChargeRupees(Number(station.pricePerKwh))} / kWh`
        : "Rate not provided";
    const selectButton = document.createElement("button");
    selectButton.type = "button";
    selectButton.textContent = "Select this station";
    selectButton.disabled = Number(station.availableChargers) <= 0;
    selectButton.addEventListener("click", () => selectChargeStation(station));
    const routeButton = document.createElement("button");
    routeButton.type = "button";
    routeButton.className = "charge-popup-route";
    routeButton.textContent = "Show route";
    routeButton.addEventListener("click", () => showChargeRoute(station));
    popup.append(name, rate, selectButton, routeButton);
    return popup;
}

function selectChargeStation(station) {
    if (Number(station.availableChargers) <= 0) return;
    if (chargeState.routeStation
        && String(chargeState.routeStation.id) !== String(station.id)) {
        clearChargeRoute();
    }
    chargeState.selectedStation = station;
    const stationCode = station.stationCode
        || `EV-PUNE-${String(station.id).padStart(3, "0")}`;
    if (chargeElements.stationCode) chargeElements.stationCode.value = stationCode;
    chargeState.reviewed = false;
    chargeElements.selectionMessage.textContent = "";
    renderChargeStations();
    updateChargeProgress();
    chargeState.markers.forEach(entry => {
        entry.marker.setIcon(L.divIcon({
            className: "charge-map-marker",
            html: `<span><i>${entry.station.id === station.id ? "✓" : "⚡"}</i></span>`,
            iconSize: [36, 42],
            iconAnchor: [18, 40],
            popupAnchor: [0, -38]
        }));
        if (String(entry.station.id) === String(station.id)) {
            chargeState.map.panTo(entry.marker.getLatLng());
            entry.marker.openPopup();
        }
    });
    updateChargeReview();
}

function renderChargeStations() {
    chargeElements.stationResults.replaceChildren();
    const stations = chargeState.stations.slice();
    if (chargeState.userCoordinates) {
        stations.sort((first, second) => {
            const firstDistance = stationDistance(first);
            const secondDistance = stationDistance(second);
            if (firstDistance === null) return 1;
            if (secondDistance === null) return -1;
            return firstDistance - secondDistance;
        });
    }

    chargeElements.stationCount.textContent =
        `${stations.length} ${stations.length === 1 ? "station" : "stations"}`;
    if (!stations.length) {
        const empty = document.createElement("p");
        empty.className = "empty-message";
        empty.textContent = "No stations found for this search. Try another city.";
        chargeElements.stationResults.append(empty);
        return;
    }

    stations.forEach(station => {
        const unavailable = Number(station.availableChargers) <= 0;
        const selected = chargeState.selectedStation
            && String(chargeState.selectedStation.id) === String(station.id);
        const card = document.createElement("article");
        card.className = `charge-station-card${selected ? " selected" : ""}${unavailable ? " unavailable" : ""}`;

        const main = document.createElement("div");
        main.className = "charge-station-card-main";
        const name = document.createElement("h3");
        name.textContent = station.name || "EV charging station";
        const city = document.createElement("p");
        city.textContent = station.city || "City not provided";
        const address = document.createElement("p");
        address.className = "charge-station-address";
        address.textContent = station.address || "Address not provided";
        main.append(name, city, address);

        const rate = document.createElement("span");
        rate.className = "charge-station-rate";
        const pricePerKwh = Number(station.pricePerKwh);
        rate.textContent = Number.isFinite(pricePerKwh)
            ? `${formatChargeRupees(pricePerKwh)} / kWh`
            : "Rate unavailable";

        const meta = document.createElement("div");
        meta.className = "charge-station-meta";
        const charger = document.createElement("span");
        charger.textContent = station.chargerType || "Charger not specified";
        const availability = document.createElement("span");
        availability.className = `charge-availability${unavailable ? " unavailable" : ""}`;
        availability.textContent = unavailable
            ? "No chargers available"
            : `${station.availableChargers} available`;
        meta.append(charger, availability);

        const distance = stationDistance(station);
        if (distance !== null) {
            const distanceLabel = document.createElement("span");
            distanceLabel.className = "charge-distance";
            distanceLabel.textContent = formatDistance(distance);
            meta.append(distanceLabel);
        }

        const select = document.createElement("button");
        select.type = "button";
        select.className = "charge-select-station";
        select.textContent = unavailable ? "Unavailable" : selected ? "Selected" : "Select station";
        select.disabled = unavailable;
        select.setAttribute("aria-pressed", String(Boolean(selected)));
        select.addEventListener("click", () => selectChargeStation(station));

        const routeButton = document.createElement("button");
        routeButton.type = "button";
        routeButton.className = "charge-route-button";
        routeButton.textContent = "Show route";
        routeButton.setAttribute("aria-label", `Show driving route to ${station.name || "this station"}`);
        routeButton.addEventListener("click", event => {
            event.stopPropagation();
            showChargeRoute(station);
        });

        card.addEventListener("click", event => {
            if (event.target !== select && event.target !== routeButton && !unavailable) {
                selectChargeStation(station);
            }
        });
        card.append(main, rate, meta, select, routeButton);
        chargeElements.stationResults.append(card);
    });
}

function renderChargeMarkers() {
    if (!chargeState.map) return;
    chargeState.markers.forEach(entry => chargeState.map.removeLayer(entry.marker));
    chargeState.markers = [];

    chargeState.stations.forEach(station => {
        const latitude = Number(station.latitude);
        const longitude = Number(station.longitude);
        if (!Number.isFinite(latitude) || !Number.isFinite(longitude)) return;
        const selected = chargeState.selectedStation
            && String(chargeState.selectedStation.id) === String(station.id);
        const marker = L.marker([latitude, longitude], {
            icon: L.divIcon({
                className: "charge-map-marker",
                html: `<span><i>${selected ? "✓" : "⚡"}</i></span>`,
                iconSize: [36, 42],
                iconAnchor: [18, 40],
                popupAnchor: [0, -38]
            })
        }).addTo(chargeState.map);
        marker.bindPopup(createStationPopup(station));
        marker.on("click", () => {
            if (Number(station.availableChargers) > 0) selectChargeStation(station);
        });
        chargeState.markers.push({ marker, station });
    });
    chargeElements.mapStatus.textContent = `${chargeState.markers.length} charging ${
        chargeState.markers.length === 1 ? "station" : "stations"
    } on the map${chargeState.userMarker ? " · your location shown" : ""}`;

    const points = chargeState.markers.map(entry => entry.marker.getLatLng());
    if (chargeState.userMarker) points.push(chargeState.userMarker.getLatLng());
    if (points.length === 1) {
        chargeState.map.setView(points[0], 13);
    } else if (points.length > 1) {
        chargeState.map.fitBounds(L.latLngBounds(points), { padding: [32, 32], maxZoom: 14 });
    } else {
        chargeState.map.setView([18.5204, 73.8567], 11);
    }
}

function clearChargeRoute() {
    chargeState.routeRequestId += 1;
    if (chargeState.routeController) {
        chargeState.routeController.abort();
        chargeState.routeController = null;
    }
    if (chargeState.routeLayer && chargeState.map) {
        chargeState.map.removeLayer(chargeState.routeLayer);
    }
    chargeState.routeLayer = null;
    chargeState.routeStation = null;
    chargeState.routeDestination = null;
    chargeElements.routePreview.hidden = true;
    updateStartRouteButton();
}

function updateStartRouteButton() {
    const button = document.getElementById("startChargeRoute");
    if (!button) return;
    button.hidden = !chargeState.routeDestination;
}

function startChargeRouteDirections() {
    const destination = chargeState.routeDestination;
    if (!destination) {
        showChargeRouteMessage("Select a station first.", "");
        return;
    }
    const [latitude, longitude] = destination;
    const origin = chargeState.userCoordinates
        ? `&origin=${chargeState.userCoordinates[0]},${chargeState.userCoordinates[1]}`
        : "";
    const url = `https://www.google.com/maps/dir/?api=1${origin}&destination=${latitude},${longitude}&travelmode=driving`;
    window.open(url, "_blank", "noopener,noreferrer");
}

function showChargeRouteMessage(instruction, details) {
    chargeElements.routePreview.hidden = false;
    chargeElements.routeInstruction.textContent = instruction;
    chargeElements.routeDetails.textContent = details || "";
}

function showChargeRoute(station) {
    if (!chargeState.map) {
        showChargeRouteMessage("The map is unavailable.", "You can still search stations by city.");
        return;
    }
    if (Number(station.availableChargers) > 0) {
        selectChargeStation(station);
    }
    const destination = [Number(station.latitude), Number(station.longitude)];
    if (!destination.every(Number.isFinite)) {
        showChargeRouteMessage("This station has no map coordinates.", "");
        chargeState.routeDestination = null;
        updateStartRouteButton();
        return;
    }
    clearChargeRoute();
    chargeState.routeStation = station;
    chargeState.routeDestination = destination;
    updateStartRouteButton();
    const requestId = chargeState.routeRequestId;
    showChargeRouteMessage(
        `Route to ${station.name || "charging station"}`,
        "Allow location access to calculate driving directions.");

    if (chargeState.userCoordinates) {
        calculateChargeRoute(station, requestId);
        return;
    }
    useChargeLocation(coordinates => {
        if (requestId === chargeState.routeRequestId) {
            calculateChargeRoute(station, requestId, coordinates);
        }
    });
}

async function calculateChargeRoute(station, requestId, originOverride) {
    const origin = originOverride || chargeState.userCoordinates;
    if (!origin || requestId !== chargeState.routeRequestId) return;
    const controller = new AbortController();
    chargeState.routeController = controller;
    showChargeRouteMessage(
        `Finding route to ${station.name || "charging station"}…`,
        "Calculating a driving route from your current location.");
    const [originLatitude, originLongitude] = origin;
    const destinationLatitude = Number(station.latitude);
    const destinationLongitude = Number(station.longitude);
    const url = `https://router.project-osrm.org/route/v1/driving/${originLongitude},${originLatitude};${destinationLongitude},${destinationLatitude}?overview=full&steps=true&geometries=geojson`;
    const timeout = window.setTimeout(() => controller.abort(), 12000);

    try {
        const response = await fetch(url, { signal: controller.signal });
        if (!response.ok) throw new Error("The routing service is temporarily unavailable.");
        const result = await response.json();
        const route = result.routes && result.routes[0];
        if (result.code !== "Ok" || !route || !route.geometry
            || !Array.isArray(route.geometry.coordinates)) {
            throw new Error("No driving route was found for this location and station.");
        }
        if (requestId !== chargeState.routeRequestId) return;

        const coordinates = route.geometry.coordinates
            .filter(point => Array.isArray(point) && Number.isFinite(point[0]) && Number.isFinite(point[1]))
            .map(point => [point[1], point[0]]);
        if (coordinates.length < 2) throw new Error("The routing service returned an incomplete route.");
        const routeLine = L.polyline(coordinates, {
            color: "#fff",
            weight: 10,
            opacity: .9,
            lineCap: "round",
            lineJoin: "round"
        });
        const routeHighlight = L.polyline(coordinates, {
            color: "#653be0",
            weight: 5,
            opacity: .96,
            lineCap: "round",
            lineJoin: "round"
        });
        chargeState.routeLayer = L.featureGroup([routeLine, routeHighlight]).addTo(chargeState.map);
        chargeState.map.fitBounds(chargeState.routeLayer.getBounds(), { padding: [38, 38], maxZoom: 15 });

        const distanceKm = (route.distance / 1000).toFixed(1);
        const durationMinutes = Math.max(1, Math.round(route.duration / 60));
        const firstStep = route.legs && route.legs[0] && Array.isArray(route.legs[0].steps)
            ? route.legs[0].steps.find(step => step.maneuver && step.maneuver.type !== "arrive")
            : null;
        showChargeRouteMessage(
            firstStep ? routeInstructionText(firstStep) : `Drive to ${station.name || "the station"}`,
            `${distanceKm} km · about ${durationMinutes} min by car`);
    } catch (error) {
        if (requestId !== chargeState.routeRequestId) return;
        const message = error.name === "AbortError"
            ? "Route calculation timed out. Try again."
            : error.message || "Could not calculate a route. Try again.";
        showChargeRouteMessage(message, "Your station selection and map are still available.");
    } finally {
        window.clearTimeout(timeout);
        if (requestId === chargeState.routeRequestId) chargeState.routeController = null;
    }
}

function routeInstructionText(step) {
    const maneuver = step.maneuver || {};
    const street = step.name ? ` on ${step.name}` : "";
    if (maneuver.instruction) return maneuver.instruction;
    if (maneuver.type === "depart") {
        return `Head ${maneuver.modifier || compassDirection(maneuver.bearing_after)}${street}`;
    }
    if (maneuver.type === "arrive") return "You have arrived at the station";
    if (maneuver.type === "roundabout" || maneuver.type === "rotary") {
        const exit = maneuver.exit ? `, take exit ${maneuver.exit}` : "";
        return `At the roundabout${exit}${street}`;
    }
    const modifier = maneuver.modifier ? ` ${maneuver.modifier}` : "";
    const action = maneuver.type === "turn" ? "Turn"
        : maneuver.type === "merge" ? "Merge"
            : maneuver.type === "fork" ? "Keep"
                : maneuver.type === "on ramp" ? "Take the ramp"
                    : maneuver.type === "continue" ? "Continue"
                        : "Proceed";
    return `${action}${modifier}${street}`;
}

function compassDirection(bearing) {
    if (!Number.isFinite(bearing)) return "ahead";
    return ["north", "northeast", "east", "southeast", "south", "southwest", "west", "northwest"][
        Math.round(((bearing % 360) + 360) % 360 / 45) % 8
    ];
}

function estimateCharge() {
    const target = chargeState.target;
    const station = chargeState.selectedStation;
    if (!target || !station) return null;
    const rate = Number(station.pricePerKwh);
    if (!Number.isFinite(rate) || rate <= 0) return null;
    const units = chargeState.mode === "units" ? target : target / rate;
    const amount = chargeState.mode === "amount" ? target : target * rate;
    return { amount, units, rate };
}

function updateChargeReview() {
    const station = chargeState.selectedStation;
    const estimate = estimateCharge();
    const target = chargeState.target;
    const signedIn = EVSathi.isSignedIn();
    const available = station && Number(station.availableChargers) > 0;
    const enoughBalance = estimate && chargeState.walletBalance !== null
        ? chargeState.walletBalance >= estimate.amount
        : false;
    const canReview = Boolean(target && station && available && estimate && signedIn && enoughBalance);
    const rateElement = document.getElementById("planRate");
    const unitsElement = document.getElementById("planUnits");
    const costElement = document.getElementById("planCost");
    rateElement.textContent = station && Number.isFinite(Number(station.pricePerKwh))
        ? `${formatChargeRupees(Number(station.pricePerKwh))} / kWh`
        : "Select a station";
    unitsElement.textContent = estimate
        ? `${estimate.units.toFixed(2)} kWh`
        : target && chargeState.mode === "units" ? `${target.toFixed(2)} kWh` : "—";
    costElement.textContent = estimate
        ? formatChargeRupees(estimate.amount)
        : target && chargeState.mode === "amount" ? formatChargeRupees(target) : "—";
    renderChargeOptions();

    chargeElements.reviewButton.disabled = !canReview;
    chargeElements.reviewButton.textContent = !target
        ? "Choose an energy target"
        : !station ? "Choose a station"
            : !signedIn ? "Sign in to review your plan"
                : !enoughBalance ? "Add money to continue"
                    : chargeState.reviewed ? "Estimate Reviewed" : "Review & Confirm";

    if (!station || !estimate) {
        chargeElements.reviewEmpty.hidden = false;
        chargeElements.reviewDetails.hidden = true;
        chargeElements.walletWarning.hidden = true;
        return;
    }

    chargeElements.reviewEmpty.hidden = true;
    chargeElements.reviewDetails.hidden = false;
    document.getElementById("reviewStationName").textContent =
        `${station.name || "EV charging station"} · ${station.city || "Location not provided"}`;
    document.getElementById("reviewStationId").textContent = String(station.id);
    document.getElementById("reviewRate").textContent = `${formatChargeRupees(estimate.rate)} / kWh`;
    document.getElementById("reviewUnits").textContent = `${estimate.units.toFixed(2)} kWh`;
    document.getElementById("reviewCost").textContent = formatChargeRupees(estimate.amount);
    document.getElementById("reviewBalance").textContent = chargeState.walletBalance === null
        ? "Sign in to check"
        : formatChargeRupees(chargeState.walletBalance);

    const warning = !signedIn
        ? 'Sign in to check your wallet balance. <a href="login.html?redirect=charge.html">Log in</a>'
        : chargeState.walletBalance === null
            ? 'Wallet balance is unavailable. <a href="wallet.html">Open wallet</a> and try again.'
            : !enoughBalance
                ? `Your estimate is ${formatChargeRupees(estimate.amount)}, which is above your available balance. <a href="wallet.html">Add money</a> to your wallet.`
                : "";
    chargeElements.walletWarning.innerHTML = warning;
    chargeElements.walletWarning.hidden = !warning;
}

async function loadChargeWallet() {
    if (!EVSathi.isSignedIn()) {
        chargeState.walletBalance = null;
        chargeElements.balance.textContent = "Sign in to view";
        chargeElements.walletHint.textContent = "Log in to check funds against your estimate.";
        updateChargeReview();
        return;
    }
    try {
        const wallet = await EVSathi.request("/wallet");
        chargeState.walletBalance = Number(wallet.balance);
        chargeElements.balance.textContent = formatChargeRupees(chargeState.walletBalance);
        chargeElements.walletHint.textContent = "Your balance is checked against the selected estimate.";
        updateChargeReview();
    } catch (error) {
        chargeState.walletBalance = null;
        chargeElements.balance.textContent = "Balance unavailable";
        chargeElements.walletHint.textContent = error.message;
        updateChargeReview();
    }
}

async function loadChargeStations(city) {
    clearChargeRoute();
    chargeElements.stationError.hidden = true;
    chargeElements.stationCount.textContent = "Searching…";
    chargeElements.stationResults.replaceChildren();
    const query = city.trim();
    const path = query ? `/stations?city=${encodeURIComponent(query)}` : "/stations";
    try {
        const stations = await EVSathi.request(path);
        chargeState.stations = Array.isArray(stations) ? stations : [];
        if (chargeState.selectedStation
            && !chargeState.stations.some(station =>
                String(station.id) === String(chargeState.selectedStation.id))) {
            chargeState.selectedStation = null;
        }
        renderChargeStations();
        renderChargeMarkers();
        updateChargeProgress();
        updateChargeReview();
    } catch (error) {
        chargeState.stations = [];
        chargeState.selectedStation = null;
        chargeElements.stationCount.textContent = "Unavailable";
        chargeElements.stationError.textContent = error.message;
        chargeElements.stationError.hidden = false;
        chargeElements.stationResults.replaceChildren();
        renderChargeMarkers();
        updateChargeProgress();
        updateChargeReview();
    }
}

function initializeChargeMap() {
    if (!window.L) {
        const mapMessage = document.getElementById("chargeMapMessage");
        mapMessage.hidden = false;
        mapMessage.textContent = "The map could not load. You can still search and select stations from the list.";
        return;
    }
    chargeState.map = L.map("chargeMap").setView([18.5204, 73.8567], 11);
    chargeState.layers = {
        street: L.tileLayer("https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png", {
            maxZoom: 19,
            attribution: '&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a> contributors'
        }),
        satellite: L.tileLayer(
            "https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/{z}/{y}/{x}",
            {
                maxZoom: 19,
                attribution: "Tiles &copy; Esri"
            })
    };
    chargeState.layers.street.addTo(chargeState.map);
    Object.values(chargeState.layers).forEach(layer => {
        layer.on("tileerror", () => {
            const mapMessage = document.getElementById("chargeMapMessage");
            mapMessage.hidden = false;
            mapMessage.textContent = "Map tiles could not load. Check your connection or switch map view.";
        });
        layer.on("tileload", () => {
            document.getElementById("chargeMapMessage").hidden = true;
        });
    });
}

function setChargeMapLayer(layerName) {
    if (!chargeState.map || !chargeState.layers || !chargeState.layers[layerName]) return;
    if (chargeState.activeLayer !== layerName) {
        chargeState.map.removeLayer(chargeState.layers[chargeState.activeLayer]);
        chargeState.layers[layerName].addTo(chargeState.map);
        chargeState.activeLayer = layerName;
    }
    document.querySelectorAll(".charge-map-layer").forEach(button => {
        const active = button.dataset.layer === layerName;
        button.classList.toggle("active", active);
        button.setAttribute("aria-pressed", String(active));
    });
    window.requestAnimationFrame(() => chargeState.map.invalidateSize());
}

async function toggleChargeMapFullscreen() {
    const panel = document.querySelector(".charge-map-panel");
    try {
        if (document.fullscreenElement === panel) {
            await document.exitFullscreen();
        } else if (panel.requestFullscreen) {
            await panel.requestFullscreen();
        } else {
            document.getElementById("chargeMapMessage").hidden = false;
            document.getElementById("chargeMapMessage").textContent =
                "Fullscreen maps are not supported by this browser.";
            return;
        }
    } catch (error) {
        document.getElementById("chargeMapMessage").hidden = false;
        document.getElementById("chargeMapMessage").textContent =
            "Could not open fullscreen map. Use the map's zoom controls instead.";
    }
    window.requestAnimationFrame(() => chargeState.map.invalidateSize());
}

function initializeChargeMapControls() {
    document.querySelectorAll(".charge-map-layer").forEach(button => {
        button.addEventListener("click", () => setChargeMapLayer(button.dataset.layer));
    });
    document.getElementById("chargeMapFullscreen").addEventListener("click", toggleChargeMapFullscreen);
    document.addEventListener("fullscreenchange", () => {
        const fullscreen = document.fullscreenElement === document.querySelector(".charge-map-panel");
        const button = document.getElementById("chargeMapFullscreen");
        button.textContent = fullscreen ? "×" : "⛶";
        button.setAttribute("aria-label", fullscreen ? "Exit map fullscreen" : "Open map fullscreen");
        button.title = fullscreen ? "Exit map fullscreen" : "Open map fullscreen";
        window.requestAnimationFrame(() => {
            if (chargeState.map) chargeState.map.invalidateSize();
        });
    });
}

function useChargeLocation(onSuccess) {
    if (!navigator.geolocation) {
        if (onSuccess) {
            showChargeRouteMessage(
                "Location is not supported by this browser.",
                "You can still search stations by city.");
        } else {
            chargeElements.stationError.hidden = false;
            chargeElements.stationError.textContent = "Location is not supported by this browser.";
        }
        return;
    }
    chargeElements.locationButton.disabled = true;
    chargeElements.locationButton.textContent = "Finding location…";
    navigator.geolocation.getCurrentPosition(position => {
        chargeState.userCoordinates = [position.coords.latitude, position.coords.longitude];
        if (chargeState.userMarker && chargeState.map) {
            chargeState.map.removeLayer(chargeState.userMarker);
        }
        if (chargeState.map) {
            chargeState.userMarker = L.circleMarker(chargeState.userCoordinates, {
                radius: 8, color: "#fff", fillColor: "#2673d9", fillOpacity: 1, weight: 3
            }).addTo(chargeState.map).bindPopup("Your location");
            chargeState.map.panTo(chargeState.userCoordinates);
        }
        chargeElements.stationError.hidden = true;
        chargeElements.locationButton.disabled = false;
        chargeElements.locationButton.innerHTML = '<span aria-hidden="true">◎</span> Location enabled';
        renderChargeStations();
        renderChargeMarkers();
        if (onSuccess) onSuccess(chargeState.userCoordinates);
    }, error => {
        const message = error.code === error.PERMISSION_DENIED
            ? "Location permission was denied."
            : "Could not determine your location.";
        if (onSuccess) {
            showChargeRouteMessage(
                message,
                "Press Start route to open Google driving directions, or allow location access for the in-page route.");
        } else {
            chargeElements.stationError.hidden = false;
            chargeElements.stationError.textContent = `${message} You can still search stations by city.`;
        }
        chargeElements.locationButton.disabled = false;
        chargeElements.locationButton.innerHTML = '<span aria-hidden="true">◎</span> Use my location';
    }, { enableHighAccuracy: true, timeout: 10000, maximumAge: 60000 });
}

function setPhoneVerificationStatus(message, type) {
    chargeElements.phoneStatus.textContent = message;
    chargeElements.phoneStatus.classList.toggle("error", type === "error");
    chargeElements.phoneStatus.classList.toggle("success", type === "success");
}

function updatePhoneVerificationControls() {
    const verification = chargeState.phoneVerification;
    const canRequest = Boolean(verification
        && verification.smsNotificationsEnabled
        && !verification.phoneVerified
        && verification.otpConfigured);
    const secondsRemaining = Math.max(0, Math.ceil((chargeState.phoneResendAt - Date.now()) / 1000));
    chargeElements.sendPhoneOtpButton.disabled = !canRequest || secondsRemaining > 0;
    if (secondsRemaining > 0) {
        chargeElements.sendPhoneOtpButton.textContent = `Resend in ${secondsRemaining}s`;
    } else {
        chargeElements.sendPhoneOtpButton.textContent =
            chargeState.phoneOtpPending ? "Resend OTP" : "Send verification OTP";
    }
}

function startPhoneOtpCooldown(seconds) {
    chargeState.phoneResendAt = Date.now() + seconds * 1000;
    if (chargeState.phoneCountdown) window.clearInterval(chargeState.phoneCountdown);
    updatePhoneVerificationControls();
    chargeState.phoneCountdown = window.setInterval(() => {
        updatePhoneVerificationControls();
        if (Date.now() >= chargeState.phoneResendAt) {
            window.clearInterval(chargeState.phoneCountdown);
            chargeState.phoneCountdown = null;
        }
    }, 1000);
}

async function loadPhoneVerification() {
    if (!EVSathi.isSignedIn()) {
        chargeState.phoneVerification = null;
        chargeElements.phoneNumber.textContent = "Sign in to manage mobile OTP settings.";
        chargeElements.smsConsent.checked = false;
        chargeElements.smsConsent.disabled = true;
        chargeElements.sendPhoneOtpButton.disabled = true;
        chargeElements.phoneOtpForm.hidden = true;
        setPhoneVerificationStatus("Sign in to verify your mobile for future station OTPs.", "");
        return;
    }
    try {
        const verification = await EVSathi.request("/phone-verification");
        chargeState.phoneVerification = verification;
        chargeElements.phoneNumber.textContent = verification.phoneMasked
            ? `Registered mobile: ${verification.phoneMasked}`
            : "No registered mobile number is available.";
        chargeElements.smsConsent.checked = Boolean(verification.smsNotificationsEnabled);
        chargeElements.smsConsent.disabled = false;
        chargeElements.phoneOtpForm.hidden = !chargeState.phoneOtpPending || Boolean(verification.phoneVerified);
        updatePhoneVerificationControls();
        if (verification.phoneVerified) {
            setPhoneVerificationStatus("Your registered mobile number is verified.", "success");
        } else if (!verification.otpConfigured) {
            setPhoneVerificationStatus(
                "MSG91 is not configured on the server. No SMS will be sent until the private provider settings are added.",
                "error");
        } else if (!verification.smsNotificationsEnabled) {
            setPhoneVerificationStatus("Enable SMS OTPs to verify your mobile number.", "");
        } else {
            setPhoneVerificationStatus(
                "This verifies your account mobile for future station OTPs; it does not reserve funds or start charging.",
                "");
        }
    } catch (error) {
        chargeState.phoneVerification = null;
        if (!EVSathi.isSignedIn()) {
            chargeElements.phoneNumber.textContent = "Sign in to manage mobile OTP settings.";
            chargeElements.smsConsent.checked = false;
            chargeElements.smsConsent.disabled = true;
            chargeElements.sendPhoneOtpButton.disabled = true;
            setPhoneVerificationStatus("Sign in to verify your mobile for future station OTPs.", "");
        } else {
            chargeElements.phoneNumber.textContent = "Mobile OTP settings are unavailable.";
            chargeElements.smsConsent.disabled = true;
            chargeElements.sendPhoneOtpButton.disabled = true;
            setPhoneVerificationStatus(error.message, "error");
        }
    }
}

async function updateSmsPreference() {
    const previousValue = !chargeElements.smsConsent.checked;
    chargeElements.smsConsent.disabled = true;
    try {
        const result = await EVSathi.request("/phone-verification/preferences", {
            method: "PUT",
            body: JSON.stringify({ smsNotificationsEnabled: chargeElements.smsConsent.checked })
        });
        if (chargeState.phoneVerification) {
            chargeState.phoneVerification.smsNotificationsEnabled = result.smsNotificationsEnabled;
            chargeState.phoneVerification.phoneVerified = result.phoneVerified;
        }
        if (!result.smsNotificationsEnabled) {
            chargeState.phoneOtpPending = false;
            chargeElements.phoneOtpForm.hidden = true;
            chargeElements.phoneOtpCode.value = "";
            setPhoneVerificationStatus("SMS notifications disabled.", "success");
        } else if (chargeState.phoneVerification && !chargeState.phoneVerification.otpConfigured) {
            setPhoneVerificationStatus(
                "Preference saved. MSG91 is not configured, so no SMS will be sent yet.",
                "error");
        } else {
            setPhoneVerificationStatus("SMS OTP notifications enabled for your registered mobile.", "success");
        }
    } catch (error) {
        chargeElements.smsConsent.checked = previousValue;
        setPhoneVerificationStatus(error.message, "error");
    } finally {
        chargeElements.smsConsent.disabled = false;
        updatePhoneVerificationControls();
    }
}

async function sendPhoneVerificationOtp() {
    chargeElements.sendPhoneOtpButton.disabled = true;
    try {
        const result = await EVSathi.request("/phone-verification/send", { method: "POST" });
        chargeState.phoneOtpPending = true;
        chargeElements.phoneOtpForm.hidden = false;
        chargeElements.phoneOtpCode.value = "";
        chargeElements.phoneOtpCode.focus();
        startPhoneOtpCooldown(Number(result.resendAfterSeconds) || 60);
        setPhoneVerificationStatus(
            `OTP sent to ${result.phoneMasked}. It expires in ${Math.ceil(result.expiresInSeconds / 60)} minutes.`,
            "success");
    } catch (error) {
        setPhoneVerificationStatus(error.message, "error");
    } finally {
        updatePhoneVerificationControls();
    }
}

async function verifyPhoneOtp(event) {
    event.preventDefault();
    if (!chargeElements.phoneOtpCode.reportValidity()) return;
    const button = chargeElements.phoneOtpForm.querySelector("button");
    button.disabled = true;
    try {
        await EVSathi.request("/phone-verification/verify", {
            method: "POST",
            body: JSON.stringify({ otp: chargeElements.phoneOtpCode.value.trim() })
        });
        chargeState.phoneOtpPending = false;
        if (chargeState.phoneVerification) chargeState.phoneVerification.phoneVerified = true;
        chargeElements.phoneOtpForm.hidden = true;
        chargeElements.phoneOtpCode.value = "";
        setPhoneVerificationStatus("Mobile number verified successfully.", "success");
    } catch (error) {
        setPhoneVerificationStatus(error.message, "error");
    } finally {
        button.disabled = false;
        updatePhoneVerificationControls();
    }
}

function setChargeVerificationMessage(message, success) {
    chargeElements.verificationMessage.textContent = message;
    chargeElements.verificationMessage.classList.toggle("success", Boolean(success));
}

async function verifyConfirmedChargeStation() {
    if (!EVSathi.isSignedIn()) {
        setChargeVerificationMessage("Log in and use a wallet-paid confirmed booking.", false);
        return;
    }
    const bookingId = chargeElements.bookingId.value.trim();
    const stationCode = chargeElements.stationCode.value.trim().toUpperCase();
    if (!bookingId || !stationCode) {
        setChargeVerificationMessage("Enter the Confirmed Booking ID and Station ID.", false);
        return;
    }
    chargeElements.verifyButton.disabled = true;
    chargeElements.verifyButton.textContent = "Verifying…";
    try {
        const result = await EVSathi.request("/stations/verify", {
            method: "POST",
            body: JSON.stringify({ bookingId, stationCode })
        });
        chargeState.verifiedBooking = result;
        chargeState.verificationStarted = true;
        document.getElementById("chargeVerifiedStation").textContent =
            result.stationName || "EV charging station";
        document.getElementById("chargeVerifiedCode").textContent =
            `Station ID: ${result.stationCode} · Booking #${result.bookingId}`;
        chargeElements.otpCard.hidden = false;
        setChargeVerificationMessage("Station verified. Generate your charging OTP.", true);
        updateChargeProgress();
        await generateChargeOtp();
    } catch (error) {
        setChargeVerificationMessage(error.message, false);
    } finally {
        chargeElements.verifyButton.disabled = false;
        chargeElements.verifyButton.textContent = "Verify Station";
    }
}

async function generateChargeOtp() {
    if (!chargeState.verifiedBooking) return;
    chargeElements.otpResend.disabled = true;
    try {
        const result = await EVSathi.request("/charging/otp/generate", {
            method: "POST",
            body: JSON.stringify({ bookingId: chargeState.verifiedBooking.bookingId })
        });
        chargeElements.otpValue.textContent = result.otp;
        chargeState.otpExpiresAt = Date.now() + Number(result.expiresInSeconds) * 1000;
        startChargeOtpCountdown();
        startChargeOtpResendCooldown(Number(result.resendAfterSeconds) || 60);
        setChargeVerificationMessage(
            "OTP generated securely. Enter it on the station keypad to authorize charging.",
            true);
    } catch (error) {
        setChargeVerificationMessage(error.message, false);
        chargeElements.otpResend.disabled = false;
    }
}

function startChargeOtpCountdown() {
    if (chargeState.otpCountdownTimer) clearInterval(chargeState.otpCountdownTimer);
    const update = () => {
        const remaining = Math.max(0, Math.ceil((chargeState.otpExpiresAt - Date.now()) / 1000));
        const minutes = Math.floor(remaining / 60);
        const seconds = String(remaining % 60).padStart(2, "0");
        chargeElements.otpCountdown.textContent = remaining > 0
            ? `Expires in ${minutes}:${seconds}`
            : "OTP expired — resend";
        if (remaining === 0) {
            clearInterval(chargeState.otpCountdownTimer);
            chargeState.otpCountdownTimer = null;
            chargeElements.otpValue.textContent = "------";
            chargeElements.otpResend.disabled = false;
        }
    };
    update();
    chargeState.otpCountdownTimer = setInterval(update, 1000);
}

function startChargeOtpResendCooldown(seconds) {
    if (chargeState.resendTimer) clearInterval(chargeState.resendTimer);
    let remaining = seconds;
    const update = () => {
        if (remaining <= 0) {
            chargeElements.otpResend.disabled = false;
            chargeElements.otpResend.textContent = "Resend OTP";
            clearInterval(chargeState.resendTimer);
            chargeState.resendTimer = null;
            return;
        }
        chargeElements.otpResend.disabled = true;
        chargeElements.otpResend.textContent = `Resend in ${remaining}s`;
        remaining -= 1;
    };
    update();
    chargeState.resendTimer = setInterval(update, 1000);
}

async function verifyChargeOtpAtStation() {
    const otp = chargeElements.stationOtpInput.value.trim();
    if (!/^\d{6}$/.test(otp) || !chargeState.verifiedBooking) {
        setChargeVerificationMessage("Enter the 6-digit OTP shown on this website.", false);
        return;
    }
    chargeElements.otpVerifyButton.disabled = true;
    try {
        const result = await EVSathi.request("/charging/otp/verify", {
            method: "POST",
            body: JSON.stringify({
                bookingId: chargeState.verifiedBooking.bookingId,
                stationCode: chargeState.verifiedBooking.stationCode,
                otp
            })
        });
        chargeState.otpVerified = true;
        chargeElements.otpVerifyButton.textContent = "Authorized";
        chargeElements.otpVerifyButton.disabled = true;
        await EVSathi.request("/charging/start", {
            method: "POST",
            body: JSON.stringify({ sessionId: result.sessionId })
        });
        chargeState.chargingStarted = true;
        chargeState.chargingSessionId = result.sessionId;
        setChargeVerificationMessage(
            `Charging authorized. Simulated charging session #${result.sessionId} has started.`,
            true);
        updateChargeProgress();
    } catch (error) {
        setChargeVerificationMessage(error.message, false);
    } finally {
        if (!chargeState.otpVerified) chargeElements.otpVerifyButton.disabled = false;
    }
}

function parseChargeQrValue(value) {
    try {
        const parsed = JSON.parse(value);
        return {
            stationCode: parsed.stationCode || parsed.stationId || "",
            bookingId: parsed.bookingId || ""
        };
    } catch (error) {
        const match = value.match(/(?:stationCode|stationId)=([A-Z0-9-]+)/i);
        return {
            stationCode: match ? match[1].toUpperCase() : value.trim(),
            bookingId: ""
        };
    }
}

async function startChargeQrScanner() {
    if (!window.Html5Qrcode) {
        setChargeVerificationMessage("QR scanning is unavailable. Enter the Station ID manually.", false);
        return;
    }
    chargeElements.qrBox.hidden = false;
    chargeElements.qrButton.disabled = true;
    try {
        if (!chargeState.qrScanner) chargeState.qrScanner = new Html5Qrcode("chargeQrBox");
        await chargeState.qrScanner.start(
            { facingMode: "environment" },
            { fps: 10, qrbox: { width: 220, height: 220 } },
            async decodedText => {
                const parsed = parseChargeQrValue(decodedText);
                chargeElements.stationCode.value = parsed.stationCode;
                if (parsed.bookingId) chargeElements.bookingId.value = parsed.bookingId;
                await chargeState.qrScanner.stop();
                chargeState.qrScanner.clear();
                chargeElements.qrBox.hidden = true;
                chargeElements.qrButton.disabled = false;
                setChargeVerificationMessage("QR scanned. Verify the detected Station ID.", true);
            });
    } catch (error) {
        chargeElements.qrBox.hidden = true;
        chargeElements.qrButton.disabled = false;
        setChargeVerificationMessage(
            "Camera permission was denied or unavailable. Enter the Station ID manually.",
            false);
    }
}

document.querySelectorAll(".charge-mode").forEach(button => {
    button.addEventListener("click", () => setChargeMode(button.dataset.mode));
});

document.querySelectorAll(".charge-option").forEach(button => {
    button.addEventListener("click", () => {
        chargeElements.targetInput.value = button.dataset.value;
        document.querySelectorAll(".charge-option").forEach(option =>
            option.classList.toggle("selected", option === button));
        updateChargeTarget(button.dataset.value);
    });
});

chargeElements.targetInput.addEventListener("input", () => {
    document.querySelectorAll(".charge-option").forEach(option => option.classList.remove("selected"));
    updateChargeTarget(null);
});

chargeElements.searchForm.addEventListener("submit", event => {
    event.preventDefault();
    chargeState.selectedStation = null;
    loadChargeStations(chargeElements.cityInput.value);
});

chargeElements.locationButton.addEventListener("click", useChargeLocation);
document.getElementById("clearChargeRoute").addEventListener("click", clearChargeRoute);
document.getElementById("startChargeRoute").addEventListener("click", startChargeRouteDirections);
chargeElements.reviewButton.addEventListener("click", () => {
    chargeState.reviewed = true;
    updateChargeProgress();
    chargeElements.selectionMessage.textContent =
        "Estimate reviewed. Booking, station verification, and wallet deduction are not active yet.";
    chargeElements.selectionMessage.style.color = "#237044";
});
chargeElements.verifyButton.addEventListener("click", verifyConfirmedChargeStation);
chargeElements.qrButton.addEventListener("click", startChargeQrScanner);
chargeElements.otpResend.addEventListener("click", generateChargeOtp);
chargeElements.otpVerifyButton.addEventListener("click", verifyChargeOtpAtStation);

const chargeBookingId = new URLSearchParams(window.location.search).get("bookingId");
if (chargeBookingId) chargeElements.bookingId.value = chargeBookingId;

initializeSharedNavigation();
initializeChargeMap();
initializeChargeMapControls();
renderChargeOptions();
loadChargeWallet();
loadChargeStations("Pune");
