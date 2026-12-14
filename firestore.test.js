const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";
const ADMIN_UID = "admin_789";
const ADMIN_EMAIL = "sshyamvir420@gmail.com";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

function adminContext() {
  return testEnv.authenticatedContext(ADMIN_UID, {
    email: ADMIN_EMAIL,
    email_verified: true,
  });
}

function spoofedAdminContext() {
  return testEnv.authenticatedContext("spoof_999", {
    email: ADMIN_EMAIL,
    email_verified: false,
  });
}

test("Unauthenticated user cannot read user profiles, subscriptions, mandates, payments, or invoices", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("subscriptions").where("userId", "==", ALICE_UID).get());
  await assertFails(unauthDb.collection("payment_mandates").where("userId", "==", ALICE_UID).get());
  await assertFails(unauthDb.collection("payments").where("userId", "==", ALICE_UID).get());
  await assertFails(unauthDb.collection("invoices").where("userId", "==", ALICE_UID).get());
  await assertFails(unauthDb.collection("notifications").where("userId", "==", ALICE_UID).get());
});

test("Public membership plans & public settings can be read, but only verified admin can write them", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const admDb = adminContext().firestore();
  const spoofDb = spoofedAdminContext().firestore();
  const now = new Date(Date.now() - 2000);

  const planPayload = {
    code: "BLACK",
    name: "Prime Black Concierge",
    tagline: "Private global lounge and concierge privilege",
    billingCycle: "MONTHLY",
    priceInr: 4999,
    currency: "INR",
    razorpayPlanId: "plan_prime_black_m",
    features: ["Unlimited Global Lounges", "24/7 Lifestyle Concierge"],
    active: true,
    featured: true,
    sortOrder: 1,
    createdAt: now,
    updatedAt: now,
  };

  // Non-admin & unverified-email spoof admin cannot create plans
  await assertFails(aliceDb.collection("membership_plans").doc("black_monthly").set(planPayload));
  await assertFails(spoofDb.collection("membership_plans").doc("black_monthly").set(planPayload));

  // Verified admin creates plan
  await assertSucceeds(admDb.collection("membership_plans").doc("black_monthly").set(planPayload));

  // Public & authenticated users can read plans
  await assertSucceeds(unauthDb.collection("membership_plans").get());
  await assertSucceeds(aliceDb.collection("membership_plans").doc("black_monthly").get());
});

test("User profile isolation, self-activation block, and safe profile partial update", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 2000);

  const validProfile = {
    userId: ALICE_UID,
    fullName: "Alice Vance",
    email: "alice@example.com",
    memberCode: "PC-ALICE1",
    membershipTier: "NONE",
    membershipStatus: "INACTIVE",
    role: "customer",
    createdAt: now,
    updatedAt: now,
  };

  // Cannot create profile with ACTIVE membershipStatus directly
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).set({
      ...validProfile,
      membershipTier: "BLACK",
      membershipStatus: "ACTIVE",
    })
  );

  // Cannot create profile with ghost field or @DocumentId `id`
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).set({
      ...validProfile,
      id: ALICE_UID,
    })
  );

  // Valid customer profile creation succeeds
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).set(validProfile));

  // Owner can update phone/city/fullName
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      phone: "+91 9876543210",
      city: "Mumbai",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Owner cannot self-escalate membershipStatus or role
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      membershipStatus: "ACTIVE",
      updatedAt: new Date(Date.now() - 400),
    })
  );

  // Bob cannot read or modify Alice's PII profile
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).update({ fullName: "Hacked" }));
});

test("Subscriptions and UPI AutoPay mandates: customer creates PENDING, cannot self-activate, filtered queries pass & unfiltered fail", async () => {
  const admDb = adminContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 5000);

  await assertSucceeds(
    admDb.collection("membership_plans").doc("gold_monthly").set({
      code: "GOLD",
      name: "Prime Gold",
      tagline: "Signature dining and priority access",
      billingCycle: "MONTHLY",
      priceInr: 2499,
      currency: "INR",
      features: ["Priority Access", "Partner Lounges"],
      active: true,
      featured: false,
      sortOrder: 2,
      createdAt: now,
      updatedAt: now,
    })
  );

  const pendingSub = {
    userId: ALICE_UID,
    userEmail: "alice@example.com",
    userName: "Alice Vance",
    planId: "gold_monthly",
    planCode: "GOLD",
    planName: "Prime Gold",
    billingCycle: "MONTHLY",
    amountInr: 2499,
    status: "PENDING",
    autoRenew: true,
    cancelAtPeriodEnd: false,
    createdAt: now,
    updatedAt: now,
  };

  // Customer cannot create an ACTIVE subscription directly without verified backend payment
  await assertFails(
    aliceDb.collection("subscriptions").doc("sub_hack").set({
      ...pendingSub,
      status: "ACTIVE",
    })
  );

  // Customer creates PENDING subscription linked to existing plan
  await assertSucceeds(aliceDb.collection("subscriptions").doc("sub_1").set(pendingSub));

  // Customer creates PENDING_AUTH UPI AutoPay mandate
  await assertSucceeds(
    aliceDb.collection("payment_mandates").doc("mandate_1").set({
      userId: ALICE_UID,
      subscriptionId: "sub_1",
      planName: "Prime Gold",
      upiId: "alice@okicici",
      upiApp: "GPAY",
      maxAmountInr: 2499,
      frequency: "MONTHLY",
      status: "PENDING_AUTH",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Filtered queries matching Kotlin repository succeed
  await assertSucceeds(aliceDb.collection("subscriptions").where("userId", "==", ALICE_UID).get());
  await assertSucceeds(aliceDb.collection("payment_mandates").where("userId", "==", ALICE_UID).get());

  // Unfiltered queries fail for ordinary customer
  await assertFails(aliceDb.collection("subscriptions").get());
  await assertFails(aliceDb.collection("payment_mandates").get());

  // Bob cannot read Alice's subscription or mandate
  await assertFails(bobDb.collection("subscriptions").doc("sub_1").get());
  await assertFails(bobDb.collection("payment_mandates").doc("mandate_1").get());

  // Owner can revoke mandate and cancel subscription
  await assertSucceeds(
    aliceDb.collection("payment_mandates").doc("mandate_1").update({
      status: "REVOKED",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertSucceeds(
    aliceDb.collection("subscriptions").doc("sub_1").update({
      status: "CANCELLED",
      autoRenew: false,
      cancelAtPeriodEnd: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Payments, invoices, and notifications: admin-only creation, owner read/mark-read", async () => {
  const admDb = adminContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 3000);

  const paymentPayload = {
    userId: ALICE_UID,
    subscriptionId: "sub_1",
    mandateId: "mandate_1",
    invoiceId: "inv_1",
    planName: "Prime Gold",
    amountInr: 2499,
    currency: "INR",
    paymentMethod: "UPI_AUTOPAY",
    upiApp: "GPAY",
    razorpayPaymentId: "pay_test_123",
    status: "CAPTURED",
    paidAt: now,
    createdAt: now,
    updatedAt: now,
  };

  // Customer cannot forge a captured payment or invoice
  await assertFails(aliceDb.collection("payments").doc("pay_1").set(paymentPayload));

  // Admin / backend creates verified payment, invoice, notification
  await assertSucceeds(admDb.collection("payments").doc("pay_1").set(paymentPayload));
  await assertSucceeds(
    admDb.collection("invoices").doc("inv_1").set({
      invoiceNumber: "PC-2026-0001",
      userId: ALICE_UID,
      customerName: "Alice Vance",
      customerEmail: "alice@example.com",
      subscriptionId: "sub_1",
      paymentId: "pay_1",
      planName: "Prime Gold",
      billingCycle: "MONTHLY",
      subtotalInr: 2118,
      taxInr: 381,
      totalInr: 2499,
      currency: "INR",
      status: "PAID",
      issuedAt: now,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    admDb.collection("notifications").doc("notif_1").set({
      userId: ALICE_UID,
      title: "UPI AutoPay Mandate Authorized",
      body: "Your Prime Gold recurring mandate is now active.",
      category: "MANDATE",
      read: false,
      actionRoute: "mandates",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Alice reads her own payment/invoice/notification and marks notification read
  await assertSucceeds(aliceDb.collection("payments").where("userId", "==", ALICE_UID).get());
  await assertSucceeds(aliceDb.collection("invoices").where("userId", "==", ALICE_UID).get());
  await assertSucceeds(aliceDb.collection("notifications").where("userId", "==", ALICE_UID).get());
  await assertSucceeds(
    aliceDb.collection("notifications").doc("notif_1").update({
      read: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Bob cannot read Alice's payments, invoices, or notifications
  await assertFails(bobDb.collection("payments").doc("pay_1").get());
  await assertFails(bobDb.collection("invoices").doc("inv_1").get());
  await assertFails(bobDb.collection("notifications").doc("notif_1").get());
});

test("Dynamic UPI QR payment_orders and admin_payment_config isolation: customer cannot self-mark PAID or read gateway config", async () => {
  const admDb = adminContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 3000);

  await assertSucceeds(
    admDb.collection("membership_plans").doc("gold_monthly").set({
      code: "GOLD",
      name: "Prime Gold",
      tagline: "Signature dining and priority access",
      billingCycle: "MONTHLY",
      priceInr: 2999,
      currency: "INR",
      features: ["Priority Access"],
      active: true,
      featured: true,
      sortOrder: 1,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Admin writes masked gateway config metadata; encrypted gateway_secrets is blocked from client SDKs
  await assertSucceeds(
    admDb.collection("admin_payment_config").doc("gateway").set({
      provider: "RAZORPAY",
      keyId: "rzp_test_abc123",
      keySecretMasked: "••••cdef",
      hasKeySecret: true,
      hasWebhookSecret: true,
      merchantUpiId: "primeclub@okaxis",
      merchantDisplayName: "PRIME CLUB",
      qrPaymentsEnabled: true,
      upiAutoPayEnabled: true,
      mode: "LIVE",
      updatedBy: ADMIN_EMAIL,
      updatedAt: now,
    })
  );
  await assertFails(admDb.collection("admin_payment_config").doc("gateway_secrets").get());
  await assertFails(aliceDb.collection("admin_payment_config").doc("gateway").get());

  const qrOrder = {
    orderRef: "PCORD-0001",
    userId: ALICE_UID,
    userName: "Alice Vance",
    userEmail: "alice@example.com",
    planId: "gold_monthly",
    planCode: "GOLD",
    planName: "Prime Gold",
    billingCycle: "MONTHLY",
    subtotalInr: 2542,
    taxInr: 457,
    amountInr: 2999,
    currency: "INR",
    merchantUpiId: "primeclub@okaxis",
    upiUri: "upi://pay?pa=primeclub@okaxis&pn=PRIME%20CLUB&tr=PCORD-0001&tn=Prime%20Gold&am=2999.00&cu=INR",
    paymentMethod: "UPI_QR",
    status: "QR_GENERATED",
    createdAt: now,
    updatedAt: now,
  };

  // Customer cannot create a PAID QR order directly
  await assertFails(
    aliceDb.collection("payment_orders").doc("ord_hack").set({
      ...qrOrder,
      status: "PAID",
    })
  );

  // Customer creates QR_GENERATED order and submits UTR for verification
  await assertSucceeds(aliceDb.collection("payment_orders").doc("ord_1").set(qrOrder));
  await assertSucceeds(
    aliceDb.collection("payment_orders").doc("ord_1").update({
      utrReference: "431298765432",
      status: "VERIFICATION_PENDING",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Customer CANNOT self-mark order as PAID
  await assertFails(
    aliceDb.collection("payment_orders").doc("ord_1").update({
      status: "PAID",
      updatedAt: new Date(Date.now() - 300),
    })
  );

  // Bob cannot read Alice's order
  await assertFails(bobDb.collection("payment_orders").doc("ord_1").get());

  // Verified admin can finalize order as PAID
  await assertSucceeds(
    admDb.collection("payment_orders").doc("ord_1").update({
      status: "PAID",
      razorpayPaymentId: "pay_verified_001",
      paidAt: new Date(Date.now() - 200),
      updatedAt: new Date(Date.now() - 200),
    })
  );
});

