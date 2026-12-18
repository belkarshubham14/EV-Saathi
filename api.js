"use strict";

(function () {
    const API_BASE = window.location.port === "8081"
        ? `${window.location.origin}/api`
        : "http://localhost:8081/api";

    async function request(path, options = {}) {
        const headers = { Accept: "application/json", ...(options.headers || {}) };
        if (options.body && !headers["Content-Type"]) {
            headers["Content-Type"] = "application/json";
        }

        const isAdminRequest = path.startsWith("/admin/");
        const isStationRequest = path.startsWith("/station-portal/");
        const tokenKey = isAdminRequest
            ? "evsaathiAdminToken"
            : isStationRequest ? "evsaathiStationToken" : "evsaathiToken";
        const token = localStorage.getItem(tokenKey);
        if (token) headers.Authorization = `Bearer ${token}`;

        let response;
        try {
            response = await fetch(`${API_BASE}${path}`, { ...options, headers });
        } catch (error) {
            throw new Error("Could not reach EV Saathi. Check that the backend is running on port 8081.");
        }

        const contentType = response.headers.get("content-type") || "";
        let result = null;
        if (contentType.includes("json")) {
            result = await response.json();
        }
        if (response.status === 401 && token) {
            localStorage.removeItem(tokenKey);
            if (tokenKey === "evsaathiToken") localStorage.removeItem("evsaathiUser");
            window.dispatchEvent(new Event("evsaathi:session-expired"));
        }
        if (!response.ok) {
            throw new Error(result && (result.message || result.detail)
                ? result.message || result.detail
                : `Request failed (${response.status}).`);
        }
        return result;
    }

    function currentUser() {
        try {
            return JSON.parse(localStorage.getItem("evsaathiUser") || "null");
        } catch (error) {
            return null;
        }
    }

    function storeSession(result) {
        localStorage.setItem("evsaathiToken", result.token);
        localStorage.setItem("evsaathiUser", JSON.stringify(result.user));
    }

    function signOut() {
        localStorage.removeItem("evsaathiToken");
        localStorage.removeItem("evsaathiUser");
        window.location.href = "index.html";
    }

    function isSignedIn() {
        return Boolean(localStorage.getItem("evsaathiToken"));
    }

    function escapeText(value) {
        return String(value == null ? "" : value);
    }

    window.EVSathi = { API_BASE, request, currentUser, storeSession, signOut, isSignedIn, escapeText };
})();
