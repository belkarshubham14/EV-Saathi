"use strict";

function makeElement(tag, className, text) {
    const element = document.createElement(tag);
    if (className) element.className = className;
    if (text !== undefined) element.textContent = text;
    return element;
}

function showInlineMessage(container, message, isError = true) {
    container.hidden = false;
    container.className = isError ? "error-message" : "loading-message";
    container.textContent = message;
}

function chargerClass(type) {
    return String(type || "").toLowerCase().includes("fast") ? "fast" : "normal";
}

function closeProfileDropdown(dropdown) {
    const toggle = dropdown.querySelector(".profile-toggle");
    const menu = dropdown.querySelector(".profile-menu");
    dropdown.classList.remove("open");
    toggle.setAttribute("aria-expanded", "false");
    menu.hidden = true;
}

document.addEventListener("click", event => {
    const dropdown = document.querySelector(".profile-dropdown.open");
    if (dropdown && !dropdown.contains(event.target)) closeProfileDropdown(dropdown);
});

document.addEventListener("keydown", event => {
    if (event.key !== "Escape") return;
    const dropdown = document.querySelector(".profile-dropdown.open");
    if (!dropdown) return;
    closeProfileDropdown(dropdown);
    dropdown.querySelector(".profile-toggle").focus();
});

function initializeSharedNavigation() {
    const toggle = document.querySelector(".menu-toggle");
    const nav = document.querySelector(".main-nav");
    if (toggle && nav) {
        toggle.addEventListener("click", () => {
            const isOpen = toggle.getAttribute("aria-expanded") === "true";
            toggle.setAttribute("aria-expanded", String(!isOpen));
            nav.classList.toggle("open", !isOpen);
        });
    }

    const actions = document.getElementById("authActions");
    if (!actions) return;
    actions.replaceChildren();
    if (EVSathi.isSignedIn()) {
        const user = EVSathi.currentUser();
        const dropdown = makeElement("div", "profile-dropdown");
        const toggle = makeElement("button", "profile-toggle");
        toggle.type = "button";
        toggle.setAttribute("aria-haspopup", "true");
        toggle.setAttribute("aria-expanded", "false");
        toggle.setAttribute("aria-controls", "profileMenu");
        toggle.setAttribute("aria-label", `Open profile menu for ${user ? user.name : "your account"}`);
        const avatar = makeElement("span", "profile-avatar", user && user.name ? user.name.trim().charAt(0).toUpperCase() : "U");
        const label = makeElement("span", "profile-toggle-label", "Profile");
        const chevron = makeElement("span", "profile-chevron", "⌄");
        chevron.setAttribute("aria-hidden", "true");
        toggle.append(avatar, label, chevron);

        const menu = makeElement("div", "profile-menu");
        menu.id = "profileMenu";
        menu.hidden = true;
        const summary = makeElement("div", "profile-summary");
        const name = makeElement("strong", "", user && user.name ? user.name : "EV Saathi member");
        const email = makeElement("span", "", user && user.email ? user.email : "");
        summary.append(name, email);

        const bookings = makeElement("a", "profile-menu-link", "My Bookings");
        bookings.href = "bookings.html";
        const charge = makeElement("a", "profile-menu-link", "Plan a Charge");
        charge.href = "charge.html";
        const wallet = makeElement("a", "profile-menu-link", "EV Saathi Wallet");
        wallet.href = "wallet.html";
        const signOut = makeElement("button", "", "Log out");
        signOut.className = "profile-menu-link profile-logout";
        signOut.type = "button";
        signOut.addEventListener("click", EVSathi.signOut);
        menu.append(summary, charge, bookings, wallet, signOut);
        toggle.addEventListener("click", () => {
            const isOpen = toggle.getAttribute("aria-expanded") === "true";
            dropdown.classList.toggle("open", !isOpen);
            toggle.setAttribute("aria-expanded", String(!isOpen));
            menu.hidden = isOpen;
        });
        dropdown.append(toggle, menu);
        actions.append(dropdown);
    } else {
        const wallet = makeElement("a", "button-outline", "Wallet");
        wallet.href = "wallet.html";
        const login = makeElement("a", "button-outline", "Login");
        login.href = "login.html";
        const signup = makeElement("a", "", "Sign Up");
        signup.href = "signup.html";
        const walletInNavigation = document.querySelector('.main-nav a[href="wallet.html"]');
        if (!walletInNavigation) actions.append(wallet);
        actions.append(login, signup);
    }
}

function buildStationCard(station) {
    const card = makeElement("article", "station-card");
    const badge = makeElement("span", `charger-badge ${chargerClass(station.chargerType)}`, station.chargerType || "Charger not specified");
    const name = makeElement("h3", "", station.name || "EV charging station");
    const city = makeElement("p", "station-city", station.city || "City not provided");
    const address = makeElement("p", "station-address", station.address || "");
    const price = makeElement("p", "station-price", Number.isFinite(Number(station.pricePerKwh))
        ? `₹${Number(station.pricePerKwh).toFixed(2)} / kWh`
        : "Price not provided");
    const button = makeElement("a", "button", "View Details");
    button.href = `station.html?id=${encodeURIComponent(station.id)}`;
    card.append(badge, name, city, address, price, button);
    return card;
}

function nationwideHighlights(items) {
    const sorted = [...items].sort((left, right) => String(left.city).localeCompare(String(right.city)));
    const uniqueCities = sorted.filter((item, index) => index === 0 || item.city !== sorted[index - 1].city);
    return uniqueCities.slice(0, 3);
}

async function loadHomeStations() {
    const grid = document.getElementById("popularStations");
    const error = document.getElementById("stationsError");
    if (!grid) return;

    try {
        const stations = await EVSathi.request("/stations");
        grid.replaceChildren();
        if (!stations.length) {
            grid.append(makeElement("p", "empty-message", "No sample stations are available yet."));
            return;
        }
        nationwideHighlights(stations).forEach(station => grid.append(buildStationCard(station)));
    } catch (requestError) {
        showInlineMessage(error, requestError.message);
    }
}

async function loadHomeMechanics() {
    const list = document.getElementById("homeMechanics");
    const error = document.getElementById("mechanicsError");
    if (!list) return;

    try {
        const mechanics = await EVSathi.request("/mechanics");
        list.replaceChildren();
        if (!mechanics.length) {
            list.append(makeElement("p", "empty-message", "No sample support listings are available yet."));
            return;
        }
        nationwideHighlights(mechanics).forEach(mechanic => {
            const row = makeElement("div", "mechanic-row");
            const info = makeElement("div");
            const name = makeElement("h3", "", mechanic.name);
            const meta = makeElement("p", "", `${mechanic.city} · ${mechanic.services}`);
            info.append(name, meta);
            row.append(info);
            const phone = String(mechanic.phone || "").replace(/[^\d]/g, "");
            if (phone.length >= 7) {
                const call = makeElement("a", "call-link", "Call");
                call.href = `tel:${String(mechanic.phone).replace(/[^\d+]/g, "")}`;
                row.append(call);
            }
            list.append(row);
        });
    } catch (requestError) {
        showInlineMessage(error, requestError.message);
    }
}

function initializeHomeSearch() {
    const form = document.getElementById("homeSearchForm");
    if (!form) return;
    form.addEventListener("submit", event => {
        event.preventDefault();
        const city = document.getElementById("homeCity").value.trim();
        const query = city ? `?city=${encodeURIComponent(city)}` : "";
        window.location.href = `stations.html${query}`;
    });
}

window.addEventListener("evsaathi:session-expired", initializeSharedNavigation);

initializeSharedNavigation();
initializeHomeSearch();
loadHomeStations();
loadHomeMechanics();
