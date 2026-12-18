package com.evsaathi.backend.evagent;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.LocalDate;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.fail;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.forwardedUrl;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.hamcrest.Matchers.containsString;

@SpringBootTest(properties = {
		"app.admin.email=admin@evsaathi.test",
		"app.admin.password=admin-test-password",
		"app.msg91.auth-key=",
		"app.msg91.template-id="
})
@AutoConfigureMockMvc
class EvagentApplicationTests {

	@Autowired
	private MockMvc mockMvc;

	@Test
	void contextLoads() {
	}

	@Test
	void servesWebsiteAndPublicFinderData() throws Exception {
		mockMvc.perform(get("/"))
				.andExpect(status().isOk())
				.andExpect(forwardedUrl("index.html"));

		mockMvc.perform(get("/index.html"))
				.andExpect(status().isOk())
				.andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_HTML))
				.andExpect(content().string(containsString("EV Saathi | Charge")))
				.andExpect(content().string(containsString("Power Your Journey")));
		mockMvc.perform(get("/about.html"))
				.andExpect(status().isOk())
				.andExpect(content().string(containsString("Every journey,")));

		mockMvc.perform(get("/admin.html"))
				.andExpect(status().isOk())
				.andExpect(content().string(containsString("EV Saathi")))
				.andExpect(content().string(containsString("Welcome, Admin")));
		mockMvc.perform(get("/station-portal.html"))
				.andExpect(status().isOk())
				.andExpect(content().string(containsString("Request station access")));
		mockMvc.perform(get("/wallet.html"))
				.andExpect(status().isOk())
				.andExpect(content().string(containsString("EV Saathi Wallet")))
				.andExpect(content().string(containsString("Demo payment only")))
				.andExpect(content().string(not(containsString("chargeWalletForm"))));
		mockMvc.perform(get("/charge.html"))
				.andExpect(status().isOk())
				.andExpect(content().string(containsString("Choose Charging Amount")))
				.andExpect(content().string(containsString("Find Nearby Charging Stations")))
				.andExpect(content().string(containsString("Pay &amp; Confirm")))
				.andExpect(content().string(containsString("chargeRoutePreview")))
				.andExpect(content().string(containsString("Verify Your Charging Station")))
				.andExpect(content().string(containsString("Scan Station QR Code")))
				.andExpect(content().string(containsString("Enter Station ID")))
				.andExpect(content().string(not(containsString("chargeWalletForm"))));
		mockMvc.perform(get("/charge.css"))
				.andExpect(status().isOk());

		mockMvc.perform(get("/api/stations").param("city", "Pune"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].id").exists());
		mockMvc.perform(get("/api/stations"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(12));
		mockMvc.perform(get("/api/stations").param("city", "Mumbai"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].city").value("Mumbai"));

		mockMvc.perform(get("/api/mechanics").param("city", "Pune"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].id").exists());
		mockMvc.perform(get("/api/mechanics"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(3));
	}

	@Test
	void signupTokenCanCreateAndCancelAnOwnedBooking() throws Exception {
		String email = "test-" + UUID.randomUUID() + "@example.com";
		MvcResult signupResult = mockMvc.perform(post("/api/auth/signup")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"name\":\"EV Saathi Test\",\"email\":\"" + email
								+ "\",\"phone\":\"+919876543210\",\"password\":\"testing123\"}"))
				.andExpect(status().isCreated())
				.andReturn();
		String token = extractJsonValue(signupResult.getResponse().getContentAsString(), "token");
		assertNotNull(token);
		addDemoMoney(token, 1000);

		MvcResult bookingResult = mockMvc.perform(post("/api/bookings")
						.header("Authorization", "Bearer " + token)
						.header("Idempotency-Key", "paid-booking-" + UUID.randomUUID())
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"stationId\":\"1\",\"date\":\"" + LocalDate.now().plusDays(2)
								+ "\",\"slot\":\"2:00 PM\",\"vehicle\":\"Test EV\",\"chargingUnits\":10}"))
				.andExpect(status().isCreated())
				.andReturn();
		String bookingId = extractJsonValue(bookingResult.getResponse().getContentAsString(), "id");

		mockMvc.perform(get("/api/bookings/my")
						.header("Authorization", "Bearer " + token))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].latitude").exists())
				.andExpect(jsonPath("$[0].longitude").exists());

		mockMvc.perform(put("/api/bookings/" + bookingId + "/cancel")
						.header("Authorization", "Bearer " + token))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("CANCELLED"));
	}

	@Test
	void bookingListRequiresAuthentication() throws Exception {
		mockMvc.perform(get("/api/bookings/my"))
				.andExpect(status().isUnauthorized());
	}

	@Test
	void bookingAcceptsAnyHourlySlotAcrossTwentyFourHours() throws Exception {
		String token = signupCustomer("slots-" + UUID.randomUUID() + "@example.com", "Slots Customer");
		addDemoMoney(token, 500);
		LocalDate date = LocalDate.now().plusDays(9);

		mockMvc.perform(post("/api/bookings")
						.header("Authorization", "Bearer " + token)
						.header("Idempotency-Key", "midnight-slot-" + UUID.randomUUID())
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"stationId\":\"2\",\"date\":\"" + date
								+ "\",\"slot\":\"12:00 AM\",\"vehicle\":\"Test EV\",\"chargingUnits\":5}"))
				.andExpect(status().isCreated());

		mockMvc.perform(post("/api/bookings")
						.header("Authorization", "Bearer " + token)
						.header("Idempotency-Key", "late-slot-" + UUID.randomUUID())
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"stationId\":\"3\",\"date\":\"" + date
								+ "\",\"slot\":\"11:00 PM\",\"vehicle\":\"Test EV\",\"chargingUnits\":5}"))
				.andExpect(status().isCreated());
	}

	@Test
	void cancellingPaidBookingRefundsExactlyOnce() throws Exception {
		String token = signupCustomer("cancel-refund-" + UUID.randomUUID() + "@example.com", "Refund Customer");
		addDemoMoney(token, 500);

		MvcResult bookingResult = mockMvc.perform(post("/api/bookings")
						.header("Authorization", "Bearer " + token)
						.header("Idempotency-Key", "cancel-refund-booking-" + UUID.randomUUID())
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"stationId\":\"1\",\"date\":\"" + LocalDate.now().plusDays(8)
								+ "\",\"slot\":\"3:00 PM\",\"vehicle\":\"Test EV\",\"chargingUnits\":10}"))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.amountPaid").value(150.0))
				.andReturn();
		String bookingId = extractJsonValue(bookingResult.getResponse().getContentAsString(), "id");

		mockMvc.perform(put("/api/bookings/" + bookingId + "/cancel")
						.header("Authorization", "Bearer " + token))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("CANCELLED"))
				.andExpect(jsonPath("$.refundAmount").value(150.0))
				.andExpect(jsonPath("$.balance").value(500.0));

		mockMvc.perform(put("/api/bookings/" + bookingId + "/cancel")
						.header("Authorization", "Bearer " + token))
				.andExpect(status().isBadRequest());

		mockMvc.perform(get("/api/wallet")
						.header("Authorization", "Bearer " + token))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.balance").value(500.0))
				.andExpect(jsonPath("$.transactions[?(@.type == 'REFUND')].amount", hasItem(150.0)));
	}

	@Test
	void confirmedBookingCanVerifyStationAndCompleteSimulatedCharging() throws Exception {
		String token = signupCustomer("charging-" + UUID.randomUUID() + "@example.com", "Charging Customer");
		addDemoMoney(token, 500);

		String bookingKey = "charging-booking-" + UUID.randomUUID();
		MvcResult bookingResult = mockMvc.perform(post("/api/bookings")
						.header("Authorization", "Bearer " + token)
						.header("Idempotency-Key", bookingKey)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"stationId\":\"1\",\"date\":\"" + LocalDate.now().plusDays(7)
								+ "\",\"slot\":\"12:00 PM\",\"vehicle\":\"Test EV\",\"chargingUnits\":10}"))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.status").value("CONFIRMED"))
				.andReturn();
		String bookingId = extractJsonValue(bookingResult.getResponse().getContentAsString(), "id");

		mockMvc.perform(post("/api/stations/verify")
						.header("Authorization", "Bearer " + token)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"bookingId\":" + bookingId + ",\"stationCode\":\"EV-PUNE-001\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.verified").value(true));

		MvcResult otpResult = mockMvc.perform(post("/api/charging/otp/generate")
						.header("Authorization", "Bearer " + token)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"bookingId\":" + bookingId + "}"))
				.andExpect(status().isOk())
				.andReturn();
		String otp = extractJsonValue(otpResult.getResponse().getContentAsString(), "otp");

		mockMvc.perform(post("/api/charging/otp/verify")
						.header("Authorization", "Bearer " + token)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"bookingId\":" + bookingId
								+ ",\"stationCode\":\"EV-PUNE-001\",\"otp\":\"000000\"}"))
				.andExpect(status().isUnauthorized());

		MvcResult authorization = mockMvc.perform(post("/api/charging/otp/verify")
						.header("Authorization", "Bearer " + token)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"bookingId\":" + bookingId
								+ ",\"stationCode\":\"EV-PUNE-001\",\"otp\":\"" + otp + "\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.authorized").value(true))
				.andReturn();
		String sessionId = extractJsonValue(authorization.getResponse().getContentAsString(), "sessionId");

		mockMvc.perform(post("/api/charging/start")
						.header("Authorization", "Bearer " + token)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"sessionId\":" + sessionId + "}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("CHARGING"));

		mockMvc.perform(post("/api/charging/stop")
						.header("Authorization", "Bearer " + token)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"sessionId\":" + sessionId + ",\"unitsConsumed\":8}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("COMPLETED"))
				.andExpect(jsonPath("$.unitsConsumed").value(8.0))
				.andExpect(jsonPath("$.refundAmount").value(30.0));

		mockMvc.perform(post("/api/charging/start")
						.header("Authorization", "Bearer " + token)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"sessionId\":" + sessionId + "}"))
				.andExpect(status().isConflict());
	}

	@Test
	void paidBookingRejectsInsufficientAndDuplicateRequests() throws Exception {
		String token = signupCustomer("paid-" + UUID.randomUUID() + "@example.com", "Paid Customer");
		addDemoMoney(token, 100);

		String insufficientKey = "insufficient-paid-" + UUID.randomUUID();
		mockMvc.perform(post("/api/bookings")
						.header("Authorization", "Bearer " + token)
						.header("Idempotency-Key", insufficientKey)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"stationId\":\"1\",\"date\":\"" + LocalDate.now().plusDays(5)
								+ "\",\"slot\":\"12:00 PM\",\"vehicle\":\"Test EV\",\"chargingUnits\":10}"))
				.andExpect(status().isPaymentRequired())
				.andExpect(jsonPath("$.bookingStatus").value("PAYMENT_FAILED"))
				.andExpect(jsonPath("$.balance").value(100.0));
		mockMvc.perform(get("/api/bookings/my")
						.header("Authorization", "Bearer " + token))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(0));

		mockMvc.perform(post("/api/wallet/add-money")
						.header("Authorization", "Bearer " + token)
						.header("Idempotency-Key", "paid-topup-" + UUID.randomUUID())
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"amount\":500,\"paymentMethod\":\"DEMO_UPI\",\"simulateFailure\":false}"))
				.andExpect(status().isCreated());

		String paidKey = "paid-success-" + UUID.randomUUID();
		MvcResult paidResult = mockMvc.perform(post("/api/bookings")
						.header("Authorization", "Bearer " + token)
						.header("Idempotency-Key", paidKey)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"stationId\":\"1\",\"date\":\"" + LocalDate.now().plusDays(6)
								+ "\",\"slot\":\"1:00 PM\",\"vehicle\":\"Test EV\",\"chargingUnits\":10}"))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.status").value("CONFIRMED"))
				.andExpect(jsonPath("$.paymentStatus").value("SUCCESS"))
				.andExpect(jsonPath("$.amountPaid").value(150.0))
				.andReturn();
		String bookingId = extractJsonValue(paidResult.getResponse().getContentAsString(), "id");

		mockMvc.perform(post("/api/bookings")
						.header("Authorization", "Bearer " + token)
						.header("Idempotency-Key", paidKey)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"stationId\":\"1\",\"date\":\"" + LocalDate.now().plusDays(6)
								+ "\",\"slot\":\"1:00 PM\",\"vehicle\":\"Test EV\",\"chargingUnits\":10}"))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.id").value(Integer.parseInt(bookingId)));

		mockMvc.perform(get("/api/bookings/my")
						.header("Authorization", "Bearer " + token))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(1))
				.andExpect(jsonPath("$[0].status").value("CONFIRMED"))
				.andExpect(jsonPath("$[0].paymentStatus").value("SUCCESS"))
				.andExpect(jsonPath("$[0].chargingUnits").value(10.0))
				.andExpect(jsonPath("$[0].amountPaid").value(150.0));
	}

	@Test
	void phoneOtpRequiresCustomerConsentAndConfiguredMsg91Credentials() throws Exception {
		String token = signupCustomer("phone-" + UUID.randomUUID() + "@example.com", "Phone Customer");

		mockMvc.perform(get("/api/phone-verification"))
				.andExpect(status().isUnauthorized());

		mockMvc.perform(get("/api/phone-verification")
						.header("Authorization", "Bearer " + token))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.phoneVerified").value(false))
				.andExpect(jsonPath("$.smsNotificationsEnabled").value(false))
				.andExpect(jsonPath("$.otpConfigured").value(false))
				.andExpect(jsonPath("$.phoneMasked").value("******3210"));

		mockMvc.perform(post("/api/phone-verification/send")
						.header("Authorization", "Bearer " + token))
				.andExpect(status().isForbidden());

		mockMvc.perform(put("/api/phone-verification/preferences")
						.header("Authorization", "Bearer " + token)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"smsNotificationsEnabled\":true}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.smsNotificationsEnabled").value(true));

		mockMvc.perform(post("/api/phone-verification/send")
						.header("Authorization", "Bearer " + token))
				.andExpect(status().isServiceUnavailable())
				.andExpect(jsonPath("$.message").value(
						"SMS OTP is not configured. Set the MSG91 server environment variables first."));

		mockMvc.perform(post("/api/phone-verification/verify")
						.header("Authorization", "Bearer " + token)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"otp\":\"123456\"}"))
				.andExpect(status().isGone());

		mockMvc.perform(put("/api/phone-verification/preferences")
						.header("Authorization", "Bearer " + token)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"smsNotificationsEnabled\":false}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.smsNotificationsEnabled").value(false));
	}

	@Test
	void walletCreditsOnlySuccessfulDemoPaymentsAndRefundsOnlyOnce() throws Exception {
		String email = "wallet-" + UUID.randomUUID() + "@example.com";
		String token = signupCustomer(email, "Wallet Customer");

		mockMvc.perform(options("/api/wallet/add-money")
						.header("Origin", "http://127.0.0.1:5500")
						.header("Access-Control-Request-Method", "POST")
						.header("Access-Control-Request-Headers", "authorization,content-type,idempotency-key"))
				.andExpect(status().isOk())
				.andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
						.header().string("Access-Control-Allow-Headers", containsString("idempotency-key")));

		mockMvc.perform(get("/api/wallet"))
				.andExpect(status().isUnauthorized());
		mockMvc.perform(get("/api/wallet")
						.header("Authorization", "Bearer " + token))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.balance").value(0.0));

		String addKey = "wallet-add-" + UUID.randomUUID();
		MvcResult addResult = mockMvc.perform(post("/api/wallet/add-money")
						.header("Authorization", "Bearer " + token)
						.header("Idempotency-Key", addKey)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"amount\":100,\"paymentMethod\":\"DEMO_UPI\",\"simulateFailure\":false}"))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.status").value("SUCCESS"))
				.andExpect(jsonPath("$.balance").value(100.0))
				.andExpect(jsonPath("$.demo").value(true))
				.andReturn();
		String paymentId = extractJsonValue(addResult.getResponse().getContentAsString(), "paymentId");
		mockMvc.perform(post("/api/wallet/add-money")
						.header("Authorization", "Bearer " + token)
						.header("Idempotency-Key", addKey)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"amount\":100,\"paymentMethod\":\"DEMO_UPI\",\"simulateFailure\":false}"))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.paymentId").value(Integer.parseInt(paymentId)))
				.andExpect(jsonPath("$.balance").value(100.0));

		mockMvc.perform(post("/api/wallet/add-money")
						.header("Authorization", "Bearer " + token)
						.header("Idempotency-Key", "wallet-fail-" + UUID.randomUUID())
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"amount\":500,\"paymentMethod\":\"DEMO_CARD\",\"simulateFailure\":true}"))
				.andExpect(status().isPaymentRequired())
				.andExpect(jsonPath("$.status").value("FAILED"))
				.andExpect(jsonPath("$.balance").value(100.0));

		MvcResult insufficientCharge = mockMvc.perform(post("/api/wallet/charge")
						.header("Authorization", "Bearer " + token)
						.header("Idempotency-Key", "wallet-charge-" + UUID.randomUUID())
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"amount\":150,\"description\":\"Test charging session\"}"))
				.andExpect(status().isPaymentRequired())
				.andExpect(jsonPath("$.message").value("Insufficient wallet balance."))
				.andReturn();
		assertNotNull(insufficientCharge);

		MvcResult chargeResult = mockMvc.perform(post("/api/wallet/charge")
						.header("Authorization", "Bearer " + token)
						.header("Idempotency-Key", "wallet-charge-" + UUID.randomUUID())
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"amount\":40,\"description\":\"Test charging session\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("SUCCESS"))
				.andExpect(jsonPath("$.balance").value(60.0))
				.andReturn();
		String chargeId = extractJsonValue(
				chargeResult.getResponse().getContentAsString(), "transactionId");

		MvcResult adminLoginResult = mockMvc.perform(post("/api/auth/admin-login")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"email\":\"admin@evsaathi.test\",\"password\":\"admin-test-password\"}"))
				.andExpect(status().isOk())
				.andReturn();
		String adminToken = extractJsonValue(adminLoginResult.getResponse().getContentAsString(), "token");
		mockMvc.perform(post("/api/wallet/refunds")
						.header("Authorization", "Bearer " + adminToken)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"sourceTransactionId\":" + chargeId + ",\"actualAmount\":30}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.refundAmount").value(10.0))
				.andExpect(jsonPath("$.balance").value(70.0));
		mockMvc.perform(post("/api/wallet/refunds")
						.header("Authorization", "Bearer " + adminToken)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"sourceTransactionId\":" + chargeId + ",\"actualAmount\":30}"))
				.andExpect(status().isConflict());
		mockMvc.perform(post("/api/wallet/refunds")
						.header("Authorization", "Bearer " + token)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"sourceTransactionId\":" + chargeId + ",\"actualAmount\":0}"))
				.andExpect(status().isForbidden());
		mockMvc.perform(get("/api/wallet")
						.header("Authorization", "Bearer " + adminToken))
				.andExpect(status().isForbidden());

		mockMvc.perform(get("/api/wallet")
						.header("Authorization", "Bearer " + token))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.balance").value(70.0))
				.andExpect(jsonPath("$.totalMoneyAdded").value(100.0))
				.andExpect(jsonPath("$.totalMoneySpent").value(30.0))
				.andExpect(jsonPath("$.transactions[?(@.status == 'FAILED')]").exists())
				.andExpect(jsonPath("$.transactions[?(@.type == 'REFUND')].amount", hasItem(10.0)));

		String otherToken = signupCustomer("another-" + UUID.randomUUID() + "@example.com", "Another Customer");
		mockMvc.perform(get("/api/wallet")
						.header("Authorization", "Bearer " + otherToken))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.balance").value(0.0))
				.andExpect(jsonPath("$.transactions.length()").value(0));
	}

	@Test
	void adminDashboardShowsBookingOwnersAndRequiresAdminCredentials() throws Exception {
		String email = "customer-" + UUID.randomUUID() + "@example.com";
		MvcResult signupResult = mockMvc.perform(post("/api/auth/signup")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"name\":\"Dashboard Customer\",\"email\":\"" + email
								+ "\",\"phone\":\"+919876543210\",\"password\":\"testing123\"}"))
				.andExpect(status().isCreated())
				.andReturn();
		String customerToken = extractJsonValue(signupResult.getResponse().getContentAsString(), "token");
		addDemoMoney(customerToken, 1000);

		mockMvc.perform(post("/api/bookings")
						.header("Authorization", "Bearer " + customerToken)
						.header("Idempotency-Key", "admin-paid-" + UUID.randomUUID())
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"stationId\":\"1\",\"date\":\"" + LocalDate.now().plusDays(4)
								+ "\",\"slot\":\"11:00 AM\",\"vehicle\":\"Test EV\",\"chargingUnits\":10}"))
				.andExpect(status().isCreated());

		MvcResult adminLoginResult = mockMvc.perform(post("/api/auth/admin-login")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"email\":\"admin@evsaathi.test\",\"password\":\"admin-test-password\"}"))
				.andExpect(status().isOk())
				.andReturn();
		String adminToken = extractJsonValue(adminLoginResult.getResponse().getContentAsString(), "token");

		mockMvc.perform(get("/api/admin/dashboard")
						.header("Authorization", "Bearer " + adminToken))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.customers[*].email", hasItem(email)))
				.andExpect(jsonPath("$.customers[?(@.email == '" + email + "')].totalBookings", hasItem(1)))
				.andExpect(jsonPath("$.bookings[*].customerName", hasItem("Dashboard Customer")))
				.andExpect(jsonPath("$.bookings[*].customerEmail", hasItem(email)))
				.andExpect(jsonPath("$.bookings[*].slot", hasItem("11:00 AM")))
				.andExpect(jsonPath("$.bookings[*].stationName", hasItem("EV Power Hub")));

		mockMvc.perform(get("/api/admin/dashboard")
						.header("Authorization", "Bearer " + customerToken))
				.andExpect(status().isForbidden());
	}

	@Test
	void stationPartnerNeedsApprovalAndCanOnlySeeAndEditItsStation() throws Exception {
		String customerEmail = "station-customer-" + UUID.randomUUID() + "@example.com";
		String otherCustomerEmail = "other-customer-" + UUID.randomUUID() + "@example.com";
		String customerToken = signupCustomer(customerEmail, "Station Booking Customer");
		String otherCustomerToken = signupCustomer(otherCustomerEmail, "Other Station Customer");
		addDemoMoney(customerToken, 1000);
		addDemoMoney(otherCustomerToken, 1000);
		LocalDate bookingDate = LocalDate.now().plusDays(20);

		createBooking(customerToken, 1, bookingDate, "10:00 AM");
		createBooking(otherCustomerToken, 2, bookingDate, "11:00 AM");

		String ownerEmail = "owner-" + UUID.randomUUID() + "@example.com";
		MvcResult requestResult = mockMvc.perform(post("/api/auth/station-signup")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"name\":\"Station Owner\",\"email\":\"" + ownerEmail
								+ "\",\"phone\":\"+919876543210\","
								+ "\"password\":\"ownerpass123\",\"stationId\":\"1\"}"))
				.andExpect(status().isAccepted())
				.andExpect(jsonPath("$.status").value("PENDING"))
				.andReturn();
		String applicationId = extractJsonValue(
				requestResult.getResponse().getContentAsString(), "applicationId");
		mockMvc.perform(post("/api/auth/station-login")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"email\":\"" + ownerEmail + "\",\"password\":\"ownerpass123\"}"))
				.andExpect(status().isForbidden());

		MvcResult adminLoginResult = mockMvc.perform(post("/api/auth/admin-login")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"email\":\"admin@evsaathi.test\",\"password\":\"admin-test-password\"}"))
				.andExpect(status().isOk())
				.andReturn();
		String adminToken = extractJsonValue(adminLoginResult.getResponse().getContentAsString(), "token");
		mockMvc.perform(get("/api/admin/dashboard")
						.header("Authorization", "Bearer " + adminToken))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.stationApplications[*].email", hasItem(ownerEmail)));
		mockMvc.perform(put("/api/admin/station-operators/" + applicationId + "/approve")
						.header("Authorization", "Bearer " + adminToken))
				.andExpect(status().isOk());

		MvcResult stationLoginResult = mockMvc.perform(post("/api/auth/station-login")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"email\":\"" + ownerEmail + "\",\"password\":\"ownerpass123\"}"))
				.andExpect(status().isOk())
				.andReturn();
		String stationToken = extractJsonValue(
				stationLoginResult.getResponse().getContentAsString(), "token");
		mockMvc.perform(get("/api/station-portal/dashboard")
						.header("Authorization", "Bearer " + stationToken))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.station.name").value("EV Power Hub"))
				.andExpect(jsonPath("$.bookings[*].customerEmail", hasItem(customerEmail)))
				.andExpect(jsonPath("$.bookings[*].customerEmail", not(hasItem(otherCustomerEmail))));

		mockMvc.perform(get("/api/station-portal/dashboard")
						.header("Authorization", "Bearer " + customerToken))
				.andExpect(status().isForbidden());
		mockMvc.perform(get("/api/admin/dashboard")
						.header("Authorization", "Bearer " + stationToken))
				.andExpect(status().isForbidden());

		mockMvc.perform(put("/api/station-portal/station")
						.header("Authorization", "Bearer " + stationToken)
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"name\":\"EV Power Hub\",\"address\":\"Shivajinagar, Pune, Maharashtra\","
								+ "\"contactPhone\":\"+919876543211\",\"chargerType\":\"Fast Charging\","
								+ "\"pricePerKwh\":15.0,\"openingHours\":\"Open 24 hours\","
								+ "\"availableChargers\":2}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.contactPhone").value("+919876543211"));
		mockMvc.perform(get("/api/stations/1"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.contactPhone").value("+919876543211"));
	}

	private String signupCustomer(String email, String name) throws Exception {
		MvcResult signupResult = mockMvc.perform(post("/api/auth/signup")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"name\":\"" + name + "\",\"email\":\"" + email
								+ "\",\"phone\":\"+919876543210\",\"password\":\"testing123\"}"))
				.andExpect(status().isCreated())
				.andReturn();
		return extractJsonValue(signupResult.getResponse().getContentAsString(), "token");
	}

	private void createBooking(String token, int stationId, LocalDate date, String slot) throws Exception {
		mockMvc.perform(post("/api/bookings")
						.header("Authorization", "Bearer " + token)
						.header("Idempotency-Key", "helper-paid-" + stationId + "-" + UUID.randomUUID())
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"stationId\":\"" + stationId + "\",\"date\":\"" + date
								+ "\",\"slot\":\"" + slot + "\",\"vehicle\":\"Test EV\",\"chargingUnits\":10}"))
				.andExpect(status().isCreated());
	}

	private void addDemoMoney(String token, int amount) throws Exception {
		mockMvc.perform(post("/api/wallet/add-money")
						.header("Authorization", "Bearer " + token)
						.header("Idempotency-Key", "test-add-" + UUID.randomUUID())
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"amount\":" + amount
								+ ",\"paymentMethod\":\"DEMO_UPI\",\"simulateFailure\":false}"))
				.andExpect(status().isCreated());
	}

	private String extractJsonValue(String json, String key) {
		Matcher matcher = Pattern.compile("\"" + key + "\"\\s*:\\s*\"?([^\",}]+)\"?")
				.matcher(json);
		if (!matcher.find()) {
			fail("Expected JSON response to contain " + key);
		}
		return matcher.group(1);
	}
}
