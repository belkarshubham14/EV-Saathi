"use strict";

const walletLogin = document.getElementById("walletLogin");
const walletDashboard = document.getElementById("walletDashboard");
const walletMessage = document.getElementById("walletMessage");
let walletTransactions = [];

function formatRupees(amount) {
    return new Intl.NumberFormat("en-IN", {
        style: "currency",
        currency: "INR",
        minimumFractionDigits: 2
    }).format(Number(amount) || 0);
}

function showWalletMessage(message, isError = false) {
    walletMessage.textContent = message;
    walletMessage.hidden = !message;
    walletMessage.classList.toggle("error", isError);
    walletMessage.classList.toggle("success", !isError && Boolean(message));
}

function newIdempotencyKey() {
    if (window.crypto && typeof window.crypto.randomUUID === "function") {
        return window.crypto.randomUUID();
    }
    return `wallet-${Date.now()}-${Math.random().toString(36).slice(2)}`;
}

function transactionTypeLabel(type) {
    return {
        MONEY_ADDED: "Money Added",
        CHARGING_PAYMENT: "Charging Payment",
        REFUND: "Refund"
    }[type] || type;
}

function renderWalletTransactions() {
    const rows = document.getElementById("walletTransactionRows");
    const typeFilter = document.getElementById("transactionTypeFilter").value;
    const statusFilter = document.getElementById("transactionStatusFilter").value;
    const filtered = walletTransactions.filter(transaction =>
        (typeFilter === "ALL" || transaction.type === typeFilter)
        && (statusFilter === "ALL" || transaction.status === statusFilter));
    rows.replaceChildren();

    if (!filtered.length) {
        const row = document.createElement("tr");
        const cell = document.createElement("td");
        cell.colSpan = 5;
        cell.className = "empty-bookings";
        cell.textContent = walletTransactions.length
            ? "No transactions match these filters."
            : "No wallet transactions yet. Add demo money to get started.";
        row.append(cell);
        rows.append(row);
    } else {
        filtered.forEach(transaction => {
            const row = document.createElement("tr");
            const date = new Date(transaction.dateTime);
            const dateText = Number.isNaN(date.getTime())
                ? "—"
                : new Intl.DateTimeFormat("en-IN", {
                    dateStyle: "medium",
                    timeStyle: "short"
                }).format(date);
            const values = [
                `#${transaction.id}`,
                dateText,
                transactionTypeLabel(transaction.type),
                formatRupees(transaction.amount)
            ];
            values.forEach(value => {
                const cell = document.createElement("td");
                cell.textContent = value;
                row.append(cell);
            });
            const statusCell = document.createElement("td");
            const badge = document.createElement("span");
            badge.className = `wallet-status-badge ${String(transaction.status).toLowerCase()}`;
            badge.textContent = transaction.status === "SUCCESS"
                ? "Successful"
                : transaction.status === "FAILED" ? "Failed" : transaction.status;
            statusCell.append(badge);
            row.append(statusCell);
            rows.append(row);
        });
    }
    document.getElementById("walletTransactionCount").textContent =
        `${filtered.length} of ${walletTransactions.length} transactions`;
}

function renderWallet(data) {
    document.getElementById("walletBalance").textContent = formatRupees(data.balance);
    document.getElementById("walletTotalAdded").textContent = formatRupees(data.totalMoneyAdded);
    document.getElementById("walletTotalSpent").textContent = formatRupees(data.totalMoneySpent);
    walletTransactions = data.transactions || [];
    renderWalletTransactions();
    walletLogin.hidden = true;
    walletDashboard.hidden = false;
}

async function loadWallet() {
    if (!EVSathi.isSignedIn()) {
        walletDashboard.hidden = true;
        walletLogin.hidden = false;
        return;
    }
    try {
        renderWallet(await EVSathi.request("/wallet"));
    } catch (error) {
        if (!EVSathi.isSignedIn()) {
            walletDashboard.hidden = true;
            walletLogin.hidden = false;
            return;
        }
        showWalletMessage(error.message, true);
    }
}

document.querySelectorAll(".amount-option").forEach(button => {
    button.addEventListener("click", () => {
        document.getElementById("addMoneyAmount").value = button.dataset.amount;
        document.querySelectorAll(".amount-option").forEach(option =>
            option.classList.toggle("selected", option === button));
    });
});

document.getElementById("addMoneyAmount").addEventListener("input", () => {
    document.querySelectorAll(".amount-option").forEach(option => option.classList.remove("selected"));
});

function scrollToAddMoney() {
    if (!EVSathi.isSignedIn()) {
        window.location.href = "login.html?redirect=wallet.html";
        return;
    }
    document.getElementById("addMoneyPanel").scrollIntoView({ behavior: "smooth", block: "center" });
    document.getElementById("addMoneyAmount").focus({ preventScroll: true });
}

document.getElementById("openAddMoney").addEventListener("click", scrollToAddMoney);
document.getElementById("openAddMoneyCard").addEventListener("click", scrollToAddMoney);

document.getElementById("addMoneyForm").addEventListener("submit", async event => {
    event.preventDefault();
    const button = document.getElementById("addMoneySubmit");
    button.disabled = true;
    button.textContent = "Verifying demo payment…";
    showWalletMessage("");
    try {
        const result = await EVSathi.request("/wallet/add-money", {
            method: "POST",
            headers: { "Idempotency-Key": newIdempotencyKey() },
            body: JSON.stringify({
                amount: Number(document.getElementById("addMoneyAmount").value),
                paymentMethod: document.getElementById("demoPaymentMethod").value,
                simulateFailure: document.getElementById("simulatePaymentFailure").checked
            })
        });
        showWalletMessage(result.message, false);
        document.getElementById("addMoneyForm").reset();
        document.querySelectorAll(".amount-option").forEach(option => option.classList.remove("selected"));
        await loadWallet();
    } catch (error) {
        showWalletMessage(error.message, true);
        await loadWallet();
    } finally {
        button.disabled = false;
        button.textContent = "Confirm demo payment";
    }
});

document.getElementById("transactionTypeFilter").addEventListener("change", renderWalletTransactions);
document.getElementById("transactionStatusFilter").addEventListener("change", renderWalletTransactions);

window.addEventListener("evsaathi:session-expired", () => {
    walletDashboard.hidden = true;
    walletLogin.hidden = false;
});

loadWallet();
