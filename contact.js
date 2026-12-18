"use strict";

initializeSharedNavigation();

document.getElementById("contactForm").addEventListener("submit", event => {
    event.preventDefault();
    const formData = new FormData(event.currentTarget);
    const subject = `EV Saathi support request from ${String(formData.get("name")).trim()}`;
    const body = [
        `Name: ${String(formData.get("name")).trim()}`,
        `Email: ${String(formData.get("email")).trim()}`,
        "",
        String(formData.get("message")).trim()
    ].join("\n");
    window.location.href = `mailto:support@evsaathi.com?subject=${encodeURIComponent(subject)}&body=${encodeURIComponent(body)}`;
});
