# EV Saathi

EV Saathi is a plain HTML, CSS, and JavaScript EV charging finder and booking demo for Pune. The frontend calls a Spring Boot REST API and uses Leaflet with OpenStreetMap.

## Project layout

```text
EV Sathi/
|-- index.html
|-- stations.html
|-- station.html
|-- bookings.html
|-- wallet.html
|-- charge.html
|-- admin.html
|-- station-portal.html
|-- mechanics.html
|-- login.html
|-- signup.html
|-- contact.html
|-- about.html
|-- about.css
|-- api.js
|-- app.js
|-- stations.js
|-- station.js
|-- bookings.js
|-- wallet.js
|-- charge.js
|-- station-portal.js
|-- mechanics.js
|-- auth.js
|-- contact.js
|-- app.css
|-- charge.css
|-- images/
|-- README.md
`-- evagent/
    |-- pom.xml
    `-- src/main/java/com/evsaathi/backend/evagent/
        |-- EvagentApplication.java
        |-- Station.java
        |-- StationRepo.java
        |-- StationController.java
        |-- Mechanic.java
        |-- MechanicRepo.java
        |-- MechanicController.java
        |-- Booking.java
        |-- BookingRepo.java
        |-- BookingController.java
        |-- WalletController.java
        |-- WalletService.java
        |-- Wallet.java
        |-- WalletTransaction.java
        |-- WalletPayment.java
        |-- WalletRefund.java
        |-- StationPortalController.java
        |-- StationOperator.java
        |-- DataLoader.java
        |-- JwtService.java
        |-- JwtAuthenticationFilter.java
        `-- SecurityConfig.java
```

## Run the full website

Requirements: Java 17 or newer. Maven is included through the wrapper.

To start the backend in the background now and automatically at future Windows sign-ins, run this once from PowerShell in the project root:

```powershell
.\install-autostart.ps1
```

The startup shortcut is installed for the current Windows user. To disable automatic startup, remove `EV Saathi Backend` from the Windows Startup folder (`shell:startup`). Backend startup logs are stored under `%LOCALAPPDATA%\EVSaathi\logs`.

For a one-time foreground run or troubleshooting, open a terminal in `EV Sathi/evagent` and run:

```powershell
.\mvnw.cmd spring-boot:run
```

Open `http://localhost:8081/` for the website. Spring Boot serves the existing HTML, CSS, JavaScript, and images together with the REST API. The in-memory H2 database is seeded with twelve Maharashtra charging stations across Pune, Mumbai, Navi Mumbai, Thane, Nashik, Nagpur, Aurangabad, and Kolhapur, plus EV mechanics. H2 data, including wallet data, resets when the backend stops.

The API is available at `http://localhost:8081/api`. When a page is served by Spring Boot, it uses the same origin for API requests. If you prefer VS Code Live Server during frontend work, its pages continue to call the backend at `http://localhost:8081`.

The H2 console is at `http://localhost:8081/h2-console` (JDBC URL `jdbc:h2:mem:evdb`, user `sa`, blank password). This database resets when the backend stops.

The Charge Planner is at `http://localhost:8081/charge.html`. It loads station prices and availability from the backend, supports an energy target or rupee limit, and checks an authenticated user's wallet balance before showing an estimate. Planning does not book a charger, start a charging session, reserve funds, or deduct money; station QR / ID verification and OTP-backed simulated sessions are a later implementation stage.

On the Charge Planner, use **Show route** on a station card or map popup to preview a driving route and first instruction. Location permission is requested only after this action, and the origin/destination are sent to the public OSRM routing service to calculate the route.

The planner also lets signed-in customers opt in to an SMS OTP for verifying their registered mobile number. This account phone verification is not a charging-session OTP and does not book a station or authorize charging. MSG91 delivery requires an approved OTP template and private server environment variables; with missing settings, the UI clearly reports that SMS is unavailable and no OTP is sent. OTPs are not stored by EV Saathi, resend requests are rate-limited, and verification attempts are capped.

Configure MSG91 in the PowerShell session used to launch Spring Boot (do not put provider keys in source files or commit them):

```powershell
$env:EVSAATHI_MSG91_AUTH_KEY = "your-private-msg91-auth-key"
$env:EVSAATHI_MSG91_TEMPLATE_ID = "your-approved-otp-template-id"
.\mvnw.cmd spring-boot:run
```

The SMS preference and phone-verification status are stored per customer. The registered phone is used as the recipient; the API does not accept a client-selected destination number.

The default JWT key is only for local development. Set a private key of at least 32 bytes before starting the application in a shared or production environment:

```powershell
$env:EVSAATHI_JWT_SECRET = "replace-this-with-a-private-random-key-at-least-32-bytes"
.\mvnw.cmd spring-boot:run
```

The admin dashboard is available at `http://localhost:8081/admin.html`. Configure its private login credentials locally before starting the backend:

```powershell
$env:EVSAATHI_ADMIN_EMAIL = "admin@evsaathi.local"
$securePassword = Read-Host "Set a private admin password" -AsSecureString
$env:EVSAATHI_ADMIN_PASSWORD = [System.Net.NetworkCredential]::new("", $securePassword).Password
.\mvnw.cmd spring-boot:run
```

The dashboard lists customer accounts, each customer's total and confirmed bookings, and the customer, station, date, and time slot for every booking. Only the configured admin credentials can access this data.

### Station partner portal

Station owners can open `http://localhost:8081/station-portal.html`, request access to one of the listed Pune stations, and wait for an admin to approve the request in the admin dashboard. Each station can have one owner account. After approval, the owner can sign in to view bookings and customer contact details for that station only, and update its name, address, contact phone, charger type, price, opening hours, and charger availability. Customer and pending station accounts cannot access this information.

Station partner endpoints are `POST /api/auth/station-signup`, `POST /api/auth/station-login`, `GET /api/station-portal/dashboard`, and `PUT /api/station-portal/station`. These requests use role-specific JWTs; station owners cannot access the admin API.

### Wallet and database setup

The wallet page is `http://localhost:8081/wallet.html`. Each customer receives a separate wallet. The backend owns all balance updates and records successful and failed attempts using decimal amounts; customer tokens can access only their own wallet. Demo UPI/card payments are clearly marked as simulations and do not charge real money. A successful demo credits funds only after the backend records the simulated payment as successful. To disable demo top-ups, set `EVSAATHI_DEMO_PAYMENTS_ENABLED=false`. No real payment provider is configured.

The station details page is `http://localhost:8081/station.html?id=1`. Select a charging unit amount, date, time slot, and vehicle, then choose **Pay from Wallet**. The backend validates the station rate, charging units, wallet balance, slot availability, authentication, and idempotency key before payment. Wallet debit and confirmed booking creation occur in the same database transaction. Insufficient balance creates no booking; duplicate payment requests return the existing confirmed booking without deducting funds twice.

### Station verification and charging sessions

Open `http://localhost:8081/charging.html` after a wallet-paid booking is confirmed. The page accepts the Booking ID and station code `EV-PUNE-001`, `EV-PUNE-002`, or `EV-PUNE-003`, or scans a QR payload containing `stationCode` and optionally `bookingId`. The station must match the confirmed booking, and the booking can only generate one charging session.

The backend generates a random 6-digit OTP, stores only its SHA-256 hash, expires it after 2 minutes, limits it to 5 incorrect attempts, and applies a 60-second resend cooldown. The OTP is returned only to the authenticated booking owner. The station keypad endpoint is a demo controller/API; a physical charger requires real hardware/OCPP integration and HTTPS.

The simulated charging flow uses:

| Method | Route | Purpose |
|---|---|---|
| POST | `/api/stations/verify` | Verify a manual station code against an owned confirmed booking |
| POST | `/api/stations/verify-qr` | Verify a QR station code against an owned confirmed booking |
| POST | `/api/charging/otp/generate` | Generate an owner-only, hashed 6-digit OTP |
| POST | `/api/charging/otp/verify` | One-time OTP authorization and charging-session creation |
| POST | `/api/charging/start` | Start an authorized simulated charging session |
| POST | `/api/charging/stop` | Stop a session and apply an exact automatic refund |
| GET | `/api/charging/session/{id}` | Read an owned charging-session dashboard |

The default profile remains H2 for simple local runs. For persistent MySQL storage:

1. Install and start MySQL, then create the database and application user:

   ```sql
   CREATE DATABASE evsaathi CHARACTER SET utf8mb4;
   CREATE USER 'evsaathi'@'localhost' IDENTIFIED BY 'choose-a-private-password';
   GRANT ALL PRIVILEGES ON evsaathi.* TO 'evsaathi'@'localhost';
   ```

2. From `EV Sathi/evagent`, set the database profile and credentials, then start Spring Boot:

   ```powershell
   $env:SPRING_PROFILES_ACTIVE = "mysql"
   $env:EVSAATHI_DB_URL = "jdbc:mysql://localhost:3306/evsaathi?serverTimezone=UTC"
   $env:EVSAATHI_DB_USERNAME = "evsaathi"
   $env:EVSAATHI_DB_PASSWORD = "choose-a-private-password"
   .\mvnw.cmd spring-boot:run
   ```

   The MySQL connection settings are in `src/main/resources/application-mysql.properties`. JPA creates/updates the `wallets`, `wallet_transactions`, `payments`, and `refunds` tables with foreign keys and `DECIMAL(12,2)` amounts. For production, manage schema changes with reviewed database migrations and disable demo payments.

Wallet API routes:

| Method | Route | Access |
|---|---|---|
| GET | `/api/wallet` | Customer JWT; own balance and transaction history |
| POST | `/api/wallet/add-money` | Customer JWT; demo top-up; requires `Idempotency-Key` |
| POST | `/api/wallet/charge` | Customer JWT; balance-checked wallet debit; requires `Idempotency-Key` |
| POST | `/api/wallet/refunds` | Admin JWT only; trusted session completion; refunds reserved-minus-actual amount once |

The charging refund operation is idempotent by source charging transaction and will reject repeat refunds or actual amounts above the original charge. A trusted charging-session completion flow should call it with the final measured amount; end users cannot issue refunds. Integrate and verify a real payment gateway before accepting money outside demo mode.

Run the backend tests from `EV Sathi/evagent` with:

```powershell
.\mvnw.cmd clean test
```

Browser geolocation requires localhost or HTTPS and user permission.

On Find Stations, choose **Show route** to draw a driving route on the map. Route calculation uses the public OSRM routing service, and coordinates are sent only when you request a route. My Bookings can use your current location as the origin of a station directions link.

## Main API routes

| Method | Route | Access |
|---|---|---|
| GET | `/api/stations?city=Pune` | Public |
| GET | `/api/stations/{id}` | Public |
| GET | `/api/stations/search?city=Pune` | Public; compatible search route |
| GET | `/api/mechanics?city=Pune` | Public |
| GET | `/api/mechanics/nearby?lat=18.52&lng=73.85` | Public |
| POST | `/api/auth/signup` | Public; returns a JWT |
| POST | `/api/auth/login` | Public; returns a JWT |
| GET | `/api/bookings/slots?stationId=1&date=YYYY-MM-DD` | Public |
| POST | `/api/bookings` | JWT required |
| GET | `/api/bookings/my` | JWT required |
| PUT | `/api/bookings/{id}/cancel` | JWT required; owner only |
| GET | `/api/wallet` | Customer JWT; own wallet only |
| POST | `/api/wallet/add-money` | Customer JWT; demo payment only |
| POST | `/api/wallet/charge` | Customer JWT; insufficient balance rejected |
| POST | `/api/wallet/refunds` | Admin JWT; trusted refund processing |
| GET | `/api/phone-verification` | Customer JWT; own mobile verification and SMS preference |
| PUT | `/api/phone-verification/preferences` | Customer JWT; opt in or out of SMS OTP |
| POST | `/api/phone-verification/send` | Customer JWT; sends OTP through configured MSG91 |
| POST | `/api/phone-verification/verify` | Customer JWT; verifies OTP with MSG91 |
| POST | `/api/auth/admin-login` | Configured admin credentials |
| GET | `/api/admin/dashboard` | Configured admin JWT only |

The frontend stores the JWT in `localStorage` and sends it as `Authorization: Bearer <token>` for protected requests. For production, use HTTPS, a private signing key, persistent database storage, and a reviewed token-storage strategy.

To switch from H2 to MySQL later, add the MySQL JDBC driver and update the datasource properties in `evagent/src/main/resources/application.properties`.
