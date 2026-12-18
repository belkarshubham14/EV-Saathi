"use strict";

let verifiedBooking = null;
let activeSession = null;
let qrScanner = null;
let otpResendSeconds = 0;
let otpCooldownTimer = null;

const elements = {
    bookingId: document.getElementById("chargingBookingId"),
    stationCode: document.getElementById("chargingStationCode"),
    verifyButton: document.getElementById("verifyStationButton"),
    verifyMessage: document.getElementById("chargingVerifyMessage"),
    qrButton: document.getElementById("startQrButton"),
    qrReader: document.getElementById("qrReader"),
    otpPanel: document.getElementById("otpPanel"),
    verifyPanel: document.getElementById("verifyPanel"),
    stationName: document.getElementById("verifiedStationName"),
    stationCodeText: document.getElementById("verifiedStationCode"),
    otp: document.getElementById("chargingOtp"),
    generateOtp: document.getElementById("generateOtpButton"),
    resendOtp: document.getElementById("resendOtpButton"),
    otpMessage: document.getElementById("chargingOtpMessage"),
    stationOtpInput: document.getElementById("stationOtpInput"),
    verifyOtp: document.getElementById("verifyOtpButton"),
    sessionPanel: document.getElementById("sessionPanel"),
    startCharging: document.getElementById("startChargingButton"),
    stopCharging: document.getElementById("stopChargingButton"),
    sessionMessage: document.getElementById("chargingSessionMessage")
};

function setMessage(element, message, success) {
    element.textContent = message;
    element.classList.toggle("success", Boolean(success));
}

function setStep(step) {
    for (let index = 1; index <= 3; index++) {
        document.getElementById(`chargingStep${index}`).classList.toggle(
            "active", index === step);
    }
}

function parseQrValue(value) {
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

async function verifyStation() {
    if (!EVSathi.isSignedIn()) {
        setMessage(elements.verifyMessage,
            "Please log in before verifying a station.", false);
        return;
    }
    const bookingId = elements.bookingId.value.trim();
    const stationCode = elements.stationCode.value.trim().toUpperCase();
    if (!bookingId || !stationCode) {
        setMessage(elements.verifyMessage,
            "Enter both Booking ID and Station ID.", false);
        return;
    }
    elements.verifyButton.disabled = true;
    elements.verifyButton.textContent = "Verifying…";
    try {
        const result = await EVSathi.request("/stations/verify", {
            method: "POST",
            body: JSON.stringify({ bookingId, stationCode })
        });
        verifiedBooking = result;
        elements.stationName.textContent = result.stationName;
        elements.stationCodeText.textContent =
            `Station ID: ${result.stationCode} · Booking #${result.bookingId}`;
        elements.verifyPanel.hidden = true;
        elements.otpPanel.hidden = false;
        setStep(2);
        setMessage(elements.verifyMessage, "Station verified.", true);
        await generateOtp();
    } catch (error) {
        setMessage(elements.verifyMessage, error.message, false);
    } finally {
        elements.verifyButton.disabled = false;
        elements.verifyButton.textContent = "Verify Station";
    }
}

async function generateOtp() {
    if (!verifiedBooking) return;
    elements.generateOtp.disabled = true;
    elements.resendOtp.disabled = true;
    try {
        const result = await EVSathi.request("/charging/otp/generate", {
            method: "POST",
            body: JSON.stringify({ bookingId: verifiedBooking.bookingId })
        });
        elements.otp.textContent = result.otp;
        elements.generateOtp.hidden = true;
        elements.resendOtp.hidden = false;
        otpResendSeconds = Number(result.resendAfterSeconds) || 60;
        startOtpCooldown();
        setMessage(elements.otpMessage,
            `OTP expires in ${Math.ceil(result.expiresInSeconds / 60)} minutes. It is shown only to your logged-in account.`,
            true);
    } catch (error) {
        setMessage(elements.otpMessage, error.message, false);
        elements.generateOtp.disabled = false;
    }
}

function startOtpCooldown() {
    if (otpCooldownTimer) clearInterval(otpCooldownTimer);
    const update = () => {
        if (otpResendSeconds <= 0) {
            elements.resendOtp.disabled = false;
            elements.resendOtp.textContent = "Resend OTP";
            clearInterval(otpCooldownTimer);
            otpCooldownTimer = null;
            return;
        }
        elements.resendOtp.disabled = true;
        elements.resendOtp.textContent = `Resend in ${otpResendSeconds}s`;
        otpResendSeconds -= 1;
    };
    update();
    otpCooldownTimer = setInterval(update, 1000);
}

async function verifyOtpAtStation() {
    if (!verifiedBooking) return;
    const otp = elements.stationOtpInput.value.trim();
    if (!/^\d{6}$/.test(otp)) {
        setMessage(elements.otpMessage, "Enter the 6-digit OTP.", false);
        return;
    }
    elements.verifyOtp.disabled = true;
    try {
        const result = await EVSathi.request("/charging/otp/verify", {
            method: "POST",
            body: JSON.stringify({
                bookingId: verifiedBooking.bookingId,
                stationCode: verifiedBooking.stationCode,
                otp
            })
        });
        elements.otpPanel.hidden = true;
        elements.sessionPanel.hidden = false;
        setStep(3);
        activeSession = result;
        renderSession({
            sessionId: result.sessionId,
            bookingId: result.bookingId,
            stationName: verifiedBooking.stationName,
            stationCode: result.stationCode,
            status: result.status,
            selectedUnits: verifiedBooking.chargingUnits,
            unitsConsumed: 0,
            remainingUnits: verifiedBooking.chargingUnits,
            chargingRate: verifiedBooking.chargingRate,
            estimatedAmount: 0,
            simulated: true
        });
        setMessage(elements.sessionMessage,
            "OTP accepted. The simulated charger is authorized.", true);
    } catch (error) {
        setMessage(elements.otpMessage, error.message, false);
    } finally {
        elements.verifyOtp.disabled = false;
    }
}

async function startCharging() {
    if (!activeSession) return;
    elements.startCharging.disabled = true;
    try {
        const result = await EVSathi.request("/charging/start", {
            method: "POST",
            body: JSON.stringify({ sessionId: activeSession.sessionId })
        });
        await loadSession(result.sessionId);
        elements.startCharging.hidden = true;
        elements.stopCharging.hidden = false;
        setMessage(elements.sessionMessage, "Charging started in simulated mode.", true);
    } catch (error) {
        setMessage(elements.sessionMessage, error.message, false);
        elements.startCharging.disabled = false;
    }
}

async function stopCharging() {
    if (!activeSession) return;
    elements.stopCharging.disabled = true;
    try {
        const result = await EVSathi.request("/charging/stop", {
            method: "POST",
            body: JSON.stringify({ sessionId: activeSession.sessionId })
        });
        renderSession(result);
        elements.stopCharging.hidden = true;
        setMessage(elements.sessionMessage,
            `Charging stopped. Refund: ₹${Number(result.refundAmount).toFixed(2)}.`,
            true);
    } catch (error) {
        setMessage(elements.sessionMessage, error.message, false);
    } finally {
        elements.stopCharging.disabled = false;
    }
}

async function loadSession(sessionId) {
    const result = await EVSathi.request(`/charging/session/${sessionId}`);
    activeSession = result;
    renderSession(result);
}

function renderSession(session) {
    document.getElementById("sessionId").textContent = session.sessionId || "—";
    document.getElementById("sessionStation").textContent =
        `${session.stationName || verifiedBooking?.stationName || "Station"} (${session.stationCode || verifiedBooking?.stationCode || ""})`;
    document.getElementById("sessionStatus").textContent = session.status || "—";
    document.getElementById("sessionSelectedUnits").textContent =
        `${Number(session.selectedUnits ?? verifiedBooking?.chargingUnits ?? 0).toFixed(2)} kWh`;
    document.getElementById("sessionConsumedUnits").textContent =
        `${Number(session.unitsConsumed ?? 0).toFixed(2)} kWh`;
    document.getElementById("sessionRemainingUnits").textContent =
        `${Number(session.remainingUnits ?? session.selectedUnits ?? 0).toFixed(2)} kWh`;
    document.getElementById("sessionRate").textContent =
        session.chargingRate ? `₹${Number(session.chargingRate).toFixed(2)} / kWh` : "—";
    document.getElementById("sessionAmount").textContent =
        session.estimatedAmount ? `₹${Number(session.estimatedAmount).toFixed(2)}` : "₹0.00";
}

async function startQrScanner() {
    if (!window.Html5Qrcode) {
        setMessage(elements.verifyMessage,
            "QR scanner is unavailable. Enter the Station ID manually.", false);
        return;
    }
    elements.qrReader.hidden = false;
    elements.qrButton.disabled = true;
    try {
        if (!qrScanner) qrScanner = new Html5Qrcode("qrReader");
        await qrScanner.start(
            { facingMode: "environment" },
            { fps: 10, qrbox: { width: 220, height: 220 } },
            async decodedText => {
                const parsed = parseQrValue(decodedText);
                elements.stationCode.value = parsed.stationCode;
                if (parsed.bookingId) elements.bookingId.value = parsed.bookingId;
                await qrScanner.stop();
                qrScanner.clear();
                elements.qrReader.hidden = true;
                elements.qrButton.disabled = false;
                setMessage(elements.verifyMessage,
                    "QR scanned. Verify the detected Station ID.", true);
            });
    } catch (error) {
        elements.qrReader.hidden = true;
        elements.qrButton.disabled = false;
        setMessage(elements.verifyMessage,
            "Camera permission was denied or unavailable. Enter the Station ID manually.",
            false);
    }
}

elements.verifyButton.addEventListener("click", verifyStation);
elements.generateOtp.addEventListener("click", generateOtp);
elements.resendOtp.addEventListener("click", generateOtp);
elements.verifyOtp.addEventListener("click", verifyOtpAtStation);
elements.startCharging.addEventListener("click", startCharging);
elements.stopCharging.addEventListener("click", stopCharging);
elements.qrButton.addEventListener("click", startQrScanner);

const queryBookingId = new URLSearchParams(window.location.search).get("bookingId");
if (queryBookingId) elements.bookingId.value = queryBookingId;

initializeSharedNavigation();
