"use strict";

const loginForm = document.getElementById("loginForm");
const signupForm = document.getElementById("signupForm");

function showAuthMessage(message, success = false) {
    const target = document.getElementById("authMessage");
    target.textContent = message;
    target.style.color = success ? "#16834a" : "#a63e36";
}

function getRedirectTarget() {
    const target = new URLSearchParams(window.location.search).get("redirect");
    if (!target) return "index.html";
    try {
        const url = new URL(target, window.location.href);
        if (url.origin === window.location.origin
                && (url.protocol === "http:" || url.protocol === "https:")) {
            return url.href;
        }
    } catch (error) {
        return "index.html";
    }
    return "index.html";
}

if (loginForm) {
    loginForm.addEventListener("submit", async event => {
        event.preventDefault();
        const button = document.getElementById("loginButton");
        button.disabled = true;
        button.textContent = "Logging in…";
        showAuthMessage("");
        const formData = new FormData(loginForm);

        try {
            const result = await EVSathi.request("/auth/login", {
                method: "POST",
                body: JSON.stringify({
                    email: String(formData.get("email")).trim(),
                    password: String(formData.get("password"))
                })
            });
            EVSathi.storeSession(result);
            showAuthMessage("You are signed in. Redirecting…", true);
            window.location.href = getRedirectTarget();
        } catch (error) {
            showAuthMessage(error.message);
        } finally {
            button.disabled = false;
            button.textContent = "Login";
        }
    });
}

if (signupForm) {
    signupForm.addEventListener("submit", async event => {
        event.preventDefault();
        const formData = new FormData(signupForm);
        const password = String(formData.get("password"));
        if (password !== String(formData.get("confirmPassword"))) {
            showAuthMessage("The passwords do not match.");
            return;
        }

        const button = document.getElementById("signupButton");
        button.disabled = true;
        button.textContent = "Creating account…";
        showAuthMessage("");

        try {
            const result = await EVSathi.request("/auth/signup", {
                method: "POST",
                body: JSON.stringify({
                    name: String(formData.get("name")).trim(),
                    email: String(formData.get("email")).trim(),
                    phone: String(formData.get("phone")).trim(),
                    password
                })
            });
            EVSathi.storeSession(result);
            showAuthMessage("Your account is ready. Redirecting…", true);
            window.location.href = getRedirectTarget();
        } catch (error) {
            showAuthMessage(error.message);
        } finally {
            button.disabled = false;
            button.textContent = "Sign Up";
        }
    });
}
