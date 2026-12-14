import crypto from "node:crypto";
import express, { Request, Response } from "express";
import cors from "cors";
import Razorpay from "razorpay";
import { initializeApp } from "firebase-admin/app";
import { getAuth } from "firebase-admin/auth";
import { FieldValue, getFirestore, Timestamp } from "firebase-admin/firestore";
import { onRequest } from "firebase-functions/v2/https";

initializeApp();

const DATABASE_ID =
  process.env.FIRESTORE_DATABASE_ID ||
  "ai-studio-android-primeclu-5652c158-57fa-45dc-8691-d1920d19d64e";
const db = getFirestore(DATABASE_ID);
const auth = getAuth();

const BOOTSTRAPPED_ADMIN_EMAIL = "sshyamvir420@gmail.com";

function getEncryptionKey(): Buffer | null {
  const raw = process.env.CONFIG_ENCRYPTION_KEY || "";
  if (!raw || raw.length < 16) return null;
  return crypto.createHash("sha256").update(raw).digest();
}

function encryptSecret(plaintext: string): string {
  const key = getEncryptionKey();
  if (!key) {
    throw new Error(
      "CONFIG_ENCRYPTION_KEY (16+ chars) must be set in functions/.env before saving gateway secrets in Firestore."
    );
  }
  const iv = crypto.randomBytes(12);
  const cipher = crypto.createCipheriv("aes-256-gcm", key, iv);
  const encrypted = Buffer.concat([cipher.update(plaintext, "utf8"), cipher.final()]);
  const tag = cipher.getAuthTag();
  return `${iv.toString("base64")}:${tag.toString("base64")}:${encrypted.toString("base64")}`;
}

function decryptSecret(payload: string): string {
  const key = getEncryptionKey();
  if (!key || !payload) return "";
  const parts = payload.split(":");
  if (parts.length !== 3) return "";
  const [ivB64, tagB64, dataB64] = parts;
  const decipher = crypto.createDecipheriv(
    "aes-256-gcm",
    key,
    Buffer.from(ivB64, "base64")
  );
  decipher.setAuthTag(Buffer.from(tagB64, "base64"));
  const decrypted = Buffer.concat([
    decipher.update(Buffer.from(dataB64, "base64")),
    decipher.final(),
  ]);
  return decrypted.toString("utf8");
}

function maskSecret(secret: string): string {
  if (!secret) return "";
  if (secret.length <= 4) return "••••";
  return `••••${secret.slice(-4)}`;
}

async function resolveGatewayCredentials(): Promise<{
  keyId: string;
  keySecret: string;
  webhookSecret: string;
}> {
  let keyId = process.env.RAZORPAY_KEY_ID || "";
  let keySecret = process.env.RAZORPAY_KEY_SECRET || "";
  let webhookSecret = process.env.RAZORPAY_WEBHOOK_SECRET || "";

  if (!keyId || !keySecret || !webhookSecret) {
    const secretsSnap = await db.collection("admin_payment_config").doc("gateway_secrets").get();
    if (secretsSnap.exists) {
      const data = secretsSnap.data()!;
      if (!keyId && data.keyId) keyId = String(data.keyId);
      if (!keySecret && data.keySecretEncrypted) {
        keySecret = decryptSecret(String(data.keySecretEncrypted));
      }
      if (!webhookSecret && data.webhookSecretEncrypted) {
        webhookSecret = decryptSecret(String(data.webhookSecretEncrypted));
      }
    }
  }

  return { keyId, keySecret, webhookSecret };
}

async function getRazorpayClient(): Promise<{ client: Razorpay; keyId: string; keySecret: string }> {
  const { keyId, keySecret } = await resolveGatewayCredentials();
  if (!keyId || !keySecret) {
    throw new Error(
      "Razorpay merchant credentials (RAZORPAY_KEY_ID, RAZORPAY_KEY_SECRET) are not configured."
    );
  }
  return {
    client: new Razorpay({ key_id: keyId, key_secret: keySecret }),
    keyId,
    keySecret,
  };
}

function timingSafeHexEquals(expectedHex: string, receivedHex: string): boolean {
  if (!expectedHex || !receivedHex || expectedHex.length !== receivedHex.length) {
    return false;
  }
  return crypto.timingSafeEqual(
    Buffer.from(expectedHex, "utf8"),
    Buffer.from(receivedHex, "utf8")
  );
}

interface AuthedUser {
  uid: string;
  email: string;
  emailVerified: boolean;
  name: string;
}

async function verifyBearerUser(req: Request): Promise<AuthedUser> {
  const header = req.headers.authorization || "";
  if (!header.startsWith("Bearer ")) {
    throw new Error("Missing Authorization Bearer token");
  }
  const token = header.slice("Bearer ".length).trim();
  const decoded = await auth.verifyIdToken(token);
  return {
    uid: decoded.uid,
    email: decoded.email || "",
    emailVerified: Boolean(decoded.email_verified),
    name: (decoded.name as string) || "Prime Member",
  };
}

async function isAdminUser(user: AuthedUser): Promise<boolean> {
  if (
    user.email.toLowerCase() === BOOTSTRAPPED_ADMIN_EMAIL &&
    user.emailVerified
  ) {
    return true;
  }
  const adminDoc = await db.collection("admins").doc(user.uid).get();
  return adminDoc.exists;
}

function computeNextPeriodEnd(billingCycle: string): Timestamp {
  const now = new Date();
  if (billingCycle === "YEARLY") {
    now.setFullYear(now.getFullYear() + 1);
  } else {
    now.setMonth(now.getMonth() + 1);
  }
  return Timestamp.fromDate(now);
}

function buildUpiPaymentUri(params: {
  merchantUpiId: string;
  merchantDisplayName: string;
  orderRef: string;
  planName: string;
  amountInr: number;
}): string {
  const pa = encodeURIComponent(params.merchantUpiId.trim());
  const pn = encodeURIComponent(params.merchantDisplayName.trim() || "PRIME CLUB");
  const tr = encodeURIComponent(params.orderRef);
  const tn = encodeURIComponent(`${params.planName} (${params.orderRef})`);
  const am = params.amountInr.toFixed(2);
  return `upi://pay?pa=${pa}&pn=${pn}&tr=${tr}&tn=${tn}&am=${am}&cu=INR`;
}

const app = express();

const allowedOrigins = (process.env.ALLOWED_ORIGINS || "")
  .split(",")
  .map((s) => s.trim())
  .filter(Boolean);

app.use(
  cors({
    origin: (origin, callback) => {
      if (!origin || allowedOrigins.length === 0 || allowedOrigins.includes(origin)) {
        callback(null, true);
      } else {
        callback(new Error("Origin not allowed by CORS"));
      }
    },
  })
);

app.use(
  express.json({
    verify: (req: Request & { rawBody?: Buffer }, _res, buf) => {
      req.rawBody = buf;
    },
  })
);

// 0. Admin Gateway Credentials & Merchant UPI Configuration
app.get("/v1/admin/gateway-config", async (req: Request, res: Response) => {
  try {
    const user = await verifyBearerUser(req);
    if (!(await isAdminUser(user))) {
      res.status(403).json({ error: "Admin access required." });
      return;
    }

    const gwSnap = await db.collection("admin_payment_config").doc("gateway").get();
    const pubSnap = await db.collection("settings").doc("public").get();
    const pubData = pubSnap.exists ? pubSnap.data()! : {};
    const gwData = gwSnap.exists ? gwSnap.data()! : {};

    const envKeyId = process.env.RAZORPAY_KEY_ID || "";
    const envHasSecret = Boolean(process.env.RAZORPAY_KEY_SECRET);
    const envHasWebhook = Boolean(process.env.RAZORPAY_WEBHOOK_SECRET);

    res.json({
      provider: gwData.provider || "RAZORPAY",
      keyId: envKeyId || gwData.keyId || "",
      keySecretMasked: envHasSecret
        ? maskSecret(process.env.RAZORPAY_KEY_SECRET || "")
        : gwData.keySecretMasked || "",
      hasKeySecret: envHasSecret || Boolean(gwData.hasKeySecret),
      hasWebhookSecret: envHasWebhook || Boolean(gwData.hasWebhookSecret),
      merchantUpiId: pubData.merchantUpiId || gwData.merchantUpiId || "",
      merchantDisplayName: pubData.merchantDisplayName || gwData.merchantDisplayName || "PRIME CLUB",
      qrPaymentsEnabled: pubData.qrPaymentsEnabled ?? gwData.qrPaymentsEnabled ?? true,
      upiAutoPayEnabled: pubData.upiAutoPayEnabled ?? gwData.upiAutoPayEnabled ?? true,
      mode: pubData.paymentMode || gwData.mode || "TEST_SANDBOX",
    });
  } catch (err: unknown) {
    const message = err instanceof Error ? err.message : "Failed to load gateway config";
    res.status(500).json({ error: message });
  }
});

app.post("/v1/admin/gateway-config", async (req: Request, res: Response) => {
  try {
    const user = await verifyBearerUser(req);
    if (!(await isAdminUser(user))) {
      res.status(403).json({ error: "Admin access required." });
      return;
    }

    const {
      provider = "RAZORPAY",
      keyId = "",
      keySecret = "",
      webhookSecret = "",
      merchantUpiId = "",
      merchantDisplayName = "PRIME CLUB",
      qrPaymentsEnabled = true,
      upiAutoPayEnabled = true,
      mode = "TEST_SANDBOX",
    } = req.body as {
      provider?: string;
      keyId?: string;
      keySecret?: string;
      webhookSecret?: string;
      merchantUpiId?: string;
      merchantDisplayName?: string;
      qrPaymentsEnabled?: boolean;
      upiAutoPayEnabled?: boolean;
      mode?: "TEST_SANDBOX" | "LIVE";
    };

    const cleanUpi = merchantUpiId.trim().toLowerCase();
    if (cleanUpi && !cleanUpi.includes("@")) {
      res.status(400).json({ error: "Merchant UPI ID must contain '@' (e.g. primeclub@okaxis)." });
      return;
    }

    const existingGatewaySnap = await db.collection("admin_payment_config").doc("gateway").get();
    const existingGw = existingGatewaySnap.exists ? existingGatewaySnap.data()! : {};
    const existingSecretsSnap = await db.collection("admin_payment_config").doc("gateway_secrets").get();
    const existingSecrets = existingSecretsSnap.exists ? existingSecretsSnap.data()! : {};

    const cleanKeyId = keyId.trim() || String(existingGw.keyId || "");
    const cleanKeySecret = keySecret.trim();
    const cleanWebhookSecret = webhookSecret.trim();

    if (cleanKeySecret || cleanWebhookSecret) {
      await db.collection("admin_payment_config").doc("gateway_secrets").set(
        {
          keyId: cleanKeyId,
          keySecretEncrypted: cleanKeySecret
            ? encryptSecret(cleanKeySecret)
            : existingSecrets.keySecretEncrypted || "",
          webhookSecretEncrypted: cleanWebhookSecret
            ? encryptSecret(cleanWebhookSecret)
            : existingSecrets.webhookSecretEncrypted || "",
          updatedBy: user.email,
          updatedAt: FieldValue.serverTimestamp(),
        },
        { merge: true }
      );
    }

    const hasKeySecret =
      Boolean(cleanKeySecret) ||
      Boolean(existingGw.hasKeySecret) ||
      Boolean(process.env.RAZORPAY_KEY_SECRET);
    const hasWebhookSecret =
      Boolean(cleanWebhookSecret) ||
      Boolean(existingGw.hasWebhookSecret) ||
      Boolean(process.env.RAZORPAY_WEBHOOK_SECRET);

    await db.collection("admin_payment_config").doc("gateway").set(
      {
        provider,
        keyId: cleanKeyId,
        keySecretMasked: cleanKeySecret
          ? maskSecret(cleanKeySecret)
          : String(existingGw.keySecretMasked || ""),
        hasKeySecret,
        hasWebhookSecret,
        merchantUpiId: cleanUpi,
        merchantDisplayName: merchantDisplayName.trim() || "PRIME CLUB",
        qrPaymentsEnabled: Boolean(qrPaymentsEnabled),
        upiAutoPayEnabled: Boolean(upiAutoPayEnabled),
        mode: mode === "LIVE" ? "LIVE" : "TEST_SANDBOX",
        updatedBy: user.email,
        updatedAt: FieldValue.serverTimestamp(),
      },
      { merge: true }
    );

    const publicSnap = await db.collection("settings").doc("public").get();
    const existingPub = publicSnap.exists ? publicSnap.data()! : {};
    await db.collection("settings").doc("public").set(
      {
        brandName: existingPub.brandName || "PRIME CLUB",
        tagline: existingPub.tagline || "EXPERIENCE THE PRIVILEGE.",
        supportEmail: existingPub.supportEmail || "concierge@primeclub.luxury",
        conciergePhone: existingPub.conciergePhone || "+91 22 6900 9999",
        gstPercentage: existingPub.gstPercentage ?? 18,
        merchantUpiId: cleanUpi,
        merchantDisplayName: merchantDisplayName.trim() || "PRIME CLUB",
        razorpayPublicKeyId: cleanKeyId,
        qrPaymentsEnabled: Boolean(qrPaymentsEnabled),
        upiAutoPayEnabled: Boolean(upiAutoPayEnabled),
        paymentMode: mode === "LIVE" ? "LIVE" : "TEST_SANDBOX",
        updatedAt: FieldValue.serverTimestamp(),
      },
      { merge: true }
    );

    res.json({
      ok: true,
      message: "Merchant UPI & gateway settings saved securely.",
      hasKeySecret,
      hasWebhookSecret,
    });
  } catch (err: unknown) {
    const message = err instanceof Error ? err.message : "Failed to save gateway config";
    res.status(500).json({ error: message });
  }
});

// 1. Create Dynamic One-Time UPI QR Payment Order (Does NOT enable AutoPay)
app.post("/v1/orders/create", async (req: Request, res: Response) => {
  try {
    const user = await verifyBearerUser(req);
    const { planId } = req.body as { planId?: string };
    if (!planId) {
      res.status(400).json({ error: "planId is required." });
      return;
    }

    const settingsSnap = await db.collection("settings").doc("public").get();
    const settings = settingsSnap.exists ? settingsSnap.data()! : {};
    if (settings.qrPaymentsEnabled === false) {
      res.status(403).json({ error: "UPI QR payments are currently disabled by administrator." });
      return;
    }

    const merchantUpiId = String(settings.merchantUpiId || "").trim();
    if (!merchantUpiId || !merchantUpiId.includes("@")) {
      res.status(400).json({
        error: "Admin has not configured a valid Merchant UPI ID in Payment Settings yet.",
      });
      return;
    }
    const merchantDisplayName = String(settings.merchantDisplayName || "PRIME CLUB");

    const planSnap = await db.collection("membership_plans").doc(planId).get();
    if (!planSnap.exists) {
      res.status(404).json({ error: "Membership plan not found." });
      return;
    }
    const plan = planSnap.data()!;
    if (!plan.active) {
      res.status(400).json({ error: "Selected plan is currently inactive." });
      return;
    }

    const totalInr = Number(plan.priceInr || 0);
    const gstPct = Number(settings.gstPercentage ?? 18);
    const subtotalInr = Math.round((totalInr * 100) / (100 + gstPct));
    const taxInr = totalInr - subtotalInr;

    const orderRef = db.collection("payment_orders").doc();
    const shortOrderCode = `PCORD-${orderRef.id.slice(0, 8).toUpperCase()}`;

    const { client: razorpay, keyId } = await getRazorpayClient();
    const rzpOrder = await razorpay.orders.create({
      amount: Math.round(totalInr * 100),
      currency: "INR",
      receipt: shortOrderCode,
      notes: {
        firebaseUid: user.uid,
        orderId: orderRef.id,
        planId,
        paymentMethod: "UPI_QR",
      },
    });

    let razorpayQrId = "";
    try {
      const rzpQr = await razorpay.qrCode.create({
        type: "upi_qr",
        name: `${plan.name} - ${shortOrderCode}`,
        usage: "single_use",
        fixed_amount: true,
        payment_amount: Math.round(totalInr * 100),
        description: `${plan.name} (${plan.billingCycle})`,
        notes: {
          firebaseUid: user.uid,
          orderId: orderRef.id,
          razorpayOrderId: rzpOrder.id,
        },
      });
      razorpayQrId = rzpQr.id || "";
    } catch {
      // Some Razorpay test accounts do not have qrCodes API enabled; standard order + UPI URI still works
      razorpayQrId = "";
    }

    const upiUri = buildUpiPaymentUri({
      merchantUpiId,
      merchantDisplayName,
      orderRef: shortOrderCode,
      planName: String(plan.name),
      amountInr: totalInr,
    });
    const expiresAt = Timestamp.fromDate(new Date(Date.now() + 20 * 60 * 1000));

    await orderRef.set({
      orderRef: shortOrderCode,
      userId: user.uid,
      userName: user.name,
      userEmail: user.email,
      planId,
      planCode: plan.code,
      planName: plan.name,
      billingCycle: plan.billingCycle,
      subtotalInr,
      taxInr,
      amountInr: totalInr,
      currency: "INR",
      merchantUpiId,
      upiUri,
      paymentMethod: "UPI_QR",
      razorpayOrderId: rzpOrder.id,
      razorpayQrId,
      status: "QR_GENERATED",
      expiresAt,
      createdAt: FieldValue.serverTimestamp(),
      updatedAt: FieldValue.serverTimestamp(),
    });

    res.json({
      orderId: orderRef.id,
      orderRef: shortOrderCode,
      upiUri,
      merchantUpiId,
      subtotalInr,
      taxInr,
      amountInr: totalInr,
      razorpayOrderId: rzpOrder.id,
      razorpayQrId,
      razorpayKeyId: keyId,
      status: "QR_GENERATED",
    });
  } catch (err: unknown) {
    const message = err instanceof Error ? err.message : "Failed to create QR order";
    res.status(500).json({ error: message });
  }
});

// 2. Verify One-Time Dynamic UPI QR Order via Razorpay Signature or Gateway Lookup
app.post("/v1/orders/verify", async (req: Request, res: Response) => {
  try {
    const user = await verifyBearerUser(req);
    const {
      orderId,
      razorpayOrderId,
      razorpayPaymentId,
      razorpaySignature,
    } = req.body as {
      orderId?: string;
      razorpayOrderId?: string;
      razorpayPaymentId?: string;
      razorpaySignature?: string;
    };

    if (!orderId) {
      res.status(400).json({ error: "orderId is required." });
      return;
    }

    const orderSnap = await db.collection("payment_orders").doc(orderId).get();
    if (!orderSnap.exists || orderSnap.data()!.userId !== user.uid) {
      res.status(404).json({ error: "Payment order not found for user." });
      return;
    }
    const orderData = orderSnap.data()!;
    if (orderData.status === "PAID") {
      res.json({ ok: true, status: "PAID", message: "Order already verified and activated." });
      return;
    }

    const { client: razorpay, keySecret } = await getRazorpayClient();

    let verifiedPaymentId = "";

    // Path A: Signed Razorpay Checkout callback (HMAC-SHA256)
    if (razorpayOrderId && razorpayPaymentId && razorpaySignature) {
      const expected = crypto
        .createHmac("sha256", keySecret)
        .update(`${razorpayOrderId}|${razorpayPaymentId}`)
        .digest("hex");
      if (!timingSafeHexEquals(expected, razorpaySignature)) {
        res.status(403).json({ error: "Invalid Razorpay order signature." });
        return;
      }
      const payEntity = await razorpay.payments.fetch(razorpayPaymentId);
      if (payEntity.status !== "captured" || Number(payEntity.amount) < Math.round(Number(orderData.amountInr) * 100)) {
        res.status(409).json({ error: `Payment status is '${payEntity.status}', not captured.` });
        return;
      }
      verifiedPaymentId = payEntity.id;
    } else if (orderData.razorpayOrderId) {
      // Path B: Customer scanned the dynamic QR directly; backend polls Razorpay Order payments
      const orderPayments = await razorpay.orders.fetchPayments(String(orderData.razorpayOrderId));
      const captured = orderPayments.items.find(
        (p) =>
          p.status === "captured" &&
          Number(p.amount) >= Math.round(Number(orderData.amountInr) * 100)
      );
      if (!captured) {
        res.status(202).json({
          ok: false,
          status: orderData.status,
          message: "No captured gateway payment confirmed for this QR order yet.",
        });
        return;
      }
      verifiedPaymentId = captured.id;
    } else {
      res.status(400).json({ error: "Order has no gateway reference for live verification." });
      return;
    }

    const result = await activateVerifiedQrOrder({
      orderId,
      razorpayPaymentId: verifiedPaymentId,
    });

    res.json({
      ok: true,
      status: "PAID",
      invoiceNumber: result.invoiceNumber,
      message: "Payment verified through gateway and membership activated.",
    });
  } catch (err: unknown) {
    const message = err instanceof Error ? err.message : "Order verification failed";
    res.status(500).json({ error: message });
  }
});

// 3. Create Razorpay Recurring Subscription & UPI AutoPay Mandate (Separate from One-Time QR)
app.post("/v1/subscriptions/create", async (req: Request, res: Response) => {
  try {
    const user = await verifyBearerUser(req);
    const { planId, upiId, upiApp } = req.body as {
      planId?: string;
      upiId?: string;
      upiApp?: string;
    };

    if (!planId || !upiId || !upiId.includes("@")) {
      res.status(400).json({ error: "Valid planId and upiId are required." });
      return;
    }

    const planSnap = await db.collection("membership_plans").doc(planId).get();
    if (!planSnap.exists) {
      res.status(404).json({ error: "Membership plan not found." });
      return;
    }
    const plan = planSnap.data()!;
    if (!plan.active) {
      res.status(400).json({ error: "Selected plan is currently inactive." });
      return;
    }

    const { client: razorpay } = await getRazorpayClient();
    const rzpPlanId = String(plan.razorpayPlanId || "");
    if (!rzpPlanId) {
      res.status(400).json({
        error: "Plan does not have a configured razorpayPlanId in Firestore.",
      });
      return;
    }

    const rzpSub = await razorpay.subscriptions.create({
      plan_id: rzpPlanId,
      total_count: plan.billingCycle === "YEARLY" ? 10 : 120,
      customer_notify: 1,
      notes: {
        firebaseUid: user.uid,
        planId,
        upiId: upiId.trim().toLowerCase(),
        upiApp: upiApp || "GPAY",
      },
    });

    const subRef = db.collection("subscriptions").doc();
    const mandateRef = db.collection("payment_mandates").doc();

    await subRef.set({
      userId: user.uid,
      userEmail: user.email,
      userName: user.name,
      planId,
      planCode: plan.code,
      planName: plan.name,
      billingCycle: plan.billingCycle,
      amountInr: plan.priceInr,
      status: "PENDING",
      razorpaySubscriptionId: rzpSub.id,
      mandateId: mandateRef.id,
      autoRenew: true,
      cancelAtPeriodEnd: false,
      createdAt: FieldValue.serverTimestamp(),
      updatedAt: FieldValue.serverTimestamp(),
    });

    await mandateRef.set({
      userId: user.uid,
      subscriptionId: subRef.id,
      planName: plan.name,
      upiId: upiId.trim().toLowerCase(),
      upiApp: upiApp || "GPAY",
      razorpayMandateId: rzpSub.id,
      maxAmountInr: plan.priceInr,
      frequency: plan.billingCycle,
      status: "PENDING_AUTH",
      retryCount: 0,
      shortUrl: rzpSub.short_url || "",
      createdAt: FieldValue.serverTimestamp(),
      updatedAt: FieldValue.serverTimestamp(),
    });

    res.json({
      subscriptionId: subRef.id,
      mandateId: mandateRef.id,
      razorpaySubscriptionId: rzpSub.id,
      shortUrl: rzpSub.short_url || "",
      status: "PENDING_AUTH",
    });
  } catch (err: unknown) {
    const message = err instanceof Error ? err.message : "Create subscription failed";
    res.status(500).json({ error: message });
  }
});

// 4. Verify Razorpay Checkout Payment Signature (HMAC-SHA256) for AutoPay Subscription
app.post("/v1/subscriptions/verify", async (req: Request, res: Response) => {
  try {
    const user = await verifyBearerUser(req);
    const {
      subscriptionId,
      razorpayPaymentId,
      razorpaySubscriptionId,
      razorpaySignature,
    } = req.body as {
      subscriptionId?: string;
      razorpayPaymentId?: string;
      razorpaySubscriptionId?: string;
      razorpaySignature?: string;
    };

    if (
      !subscriptionId ||
      !razorpayPaymentId ||
      !razorpaySubscriptionId ||
      !razorpaySignature
    ) {
      res.status(400).json({ error: "Missing Razorpay verification parameters." });
      return;
    }

    const { keySecret } = await resolveGatewayCredentials();
    if (!keySecret) {
      res.status(500).json({ error: "RAZORPAY_KEY_SECRET missing on server." });
      return;
    }

    const expected = crypto
      .createHmac("sha256", keySecret)
      .update(`${razorpayPaymentId}|${razorpaySubscriptionId}`)
      .digest("hex");

    if (!timingSafeHexEquals(expected, razorpaySignature)) {
      res.status(403).json({ error: "Invalid Razorpay payment signature." });
      return;
    }

    const subRef = db.collection("subscriptions").doc(subscriptionId);
    const subSnap = await subRef.get();
    if (!subSnap.exists || subSnap.data()!.userId !== user.uid) {
      res.status(404).json({ error: "Subscription not found for user." });
      return;
    }

    await activateVerifiedSubscription({
      subscriptionId,
      razorpayPaymentId,
    });

    res.json({ ok: true, message: "Verified payment and activated AutoPay membership." });
  } catch (err: unknown) {
    const message = err instanceof Error ? err.message : "Verification failed";
    res.status(500).json({ error: message });
  }
});

// 5. Razorpay Webhook Receiver (QR Credits, Recurring AutoPay Debits, Retries, Failures, Cancellations)
app.post(
  "/v1/webhooks/razorpay",
  async (req: Request & { rawBody?: Buffer }, res: Response) => {
    try {
      const { webhookSecret } = await resolveGatewayCredentials();
      const signature = String(req.headers["x-razorpay-signature"] || "");
      if (!webhookSecret || !req.rawBody) {
        res.status(500).json({ error: "Webhook verification not configured." });
        return;
      }

      const expected = crypto
        .createHmac("sha256", webhookSecret)
        .update(req.rawBody)
        .digest("hex");

      if (!timingSafeHexEquals(expected, signature)) {
        res.status(403).json({ error: "Invalid webhook signature." });
        return;
      }

      const event = req.body as {
        event: string;
        payload?: {
          subscription?: { entity?: { id: string; status: string } };
          qr_code?: { entity?: { id: string; notes?: Record<string, string> } };
          order?: { entity?: { id: string; notes?: Record<string, string> } };
          payment?: {
            entity?: {
              id: string;
              order_id?: string;
              amount: number;
              error_description?: string;
            };
          };
        };
      };

      const rzpSubId = event.payload?.subscription?.entity?.id;
      const rzpPayId = event.payload?.payment?.entity?.id || "";
      const rzpOrderId =
        event.payload?.order?.entity?.id || event.payload?.payment?.entity?.order_id || "";
      const rzpQrId = event.payload?.qr_code?.entity?.id || "";

      // A. Handle One-Time Dynamic UPI QR Order captures
      if (
        (event.event === "order.paid" ||
          event.event === "payment.captured" ||
          event.event === "qr_code.credited") &&
        (rzpOrderId || rzpQrId)
      ) {
        const orderQuery = rzpOrderId
          ? await db
              .collection("payment_orders")
              .where("razorpayOrderId", "==", rzpOrderId)
              .limit(1)
              .get()
          : await db
              .collection("payment_orders")
              .where("razorpayQrId", "==", rzpQrId)
              .limit(1)
              .get();

        if (!orderQuery.empty) {
          const orderDoc = orderQuery.docs[0];
          await activateVerifiedQrOrder({
            orderId: orderDoc.id,
            razorpayPaymentId: rzpPayId || `wh_qr_${Date.now()}`,
          });
        }
      }

      // B. Handle Recurring UPI AutoPay Subscription lifecycle events
      if (rzpSubId) {
        const subQuery = await db
          .collection("subscriptions")
          .where("razorpaySubscriptionId", "==", rzpSubId)
          .limit(1)
          .get();

        if (!subQuery.empty) {
          const subDoc = subQuery.docs[0];
          const subData = subDoc.data();

          if (
            event.event === "subscription.authenticated" ||
            event.event === "subscription.activated" ||
            event.event === "subscription.charged"
          ) {
            if (rzpPayId) {
              await activateVerifiedSubscription({
                subscriptionId: subDoc.id,
                razorpayPaymentId: rzpPayId,
              });
            } else {
              await subDoc.ref.update({
                status: "ACTIVE",
                updatedAt: FieldValue.serverTimestamp(),
              });
              if (subData.mandateId) {
                await db.collection("payment_mandates").doc(String(subData.mandateId)).update({
                  status: "ACTIVE",
                  retryCount: 0,
                  updatedAt: FieldValue.serverTimestamp(),
                });
              }
            }
          } else if (
            event.event === "payment.failed" ||
            event.event === "subscription.pending"
          ) {
            const failReason =
              event.payload?.payment?.entity?.error_description ||
              "UPI AutoPay debit failed. Gateway retry scheduled.";
            await subDoc.ref.update({
              status: "PAST_DUE",
              updatedAt: FieldValue.serverTimestamp(),
            });
            if (subData.mandateId) {
              await db.collection("payment_mandates").doc(String(subData.mandateId)).update({
                status: "RETRYING",
                retryCount: FieldValue.increment(1),
                lastFailureReason: failReason.slice(0, 240),
                updatedAt: FieldValue.serverTimestamp(),
              });
            }
            if (rzpPayId) {
              const dupFail = await db
                .collection("payments")
                .where("razorpayPaymentId", "==", rzpPayId)
                .limit(1)
                .get();
              if (dupFail.empty) {
                await db.collection("payments").add({
                  userId: subData.userId,
                  subscriptionId: subDoc.id,
                  mandateId: subData.mandateId || "",
                  planName: subData.planName,
                  amountInr: Number(subData.amountInr || 0),
                  currency: "INR",
                  paymentMethod: "UPI_AUTOPAY",
                  razorpayPaymentId: rzpPayId,
                  status: "FAILED",
                  failureReason: failReason.slice(0, 240),
                  createdAt: FieldValue.serverTimestamp(),
                  updatedAt: FieldValue.serverTimestamp(),
                });
              }
            }
            await db.collection("notifications").add({
              userId: subData.userId,
              title: "UPI AutoPay Debit Failed (Retrying)",
              body: failReason.slice(0, 380),
              category: "PAYMENT",
              read: false,
              actionRoute: "mandates",
              createdAt: FieldValue.serverTimestamp(),
              updatedAt: FieldValue.serverTimestamp(),
            });
          } else if (event.event === "subscription.halted") {
            await subDoc.ref.update({
              status: "PAST_DUE",
              updatedAt: FieldValue.serverTimestamp(),
            });
            if (subData.mandateId) {
              await db.collection("payment_mandates").doc(String(subData.mandateId)).update({
                status: "FAILED",
                lastFailureReason: "Max AutoPay retries exhausted. Please re-authorize mandate.",
                updatedAt: FieldValue.serverTimestamp(),
              });
            }
            await db.collection("notifications").add({
              userId: subData.userId,
              title: "UPI AutoPay Halted",
              body: "Multiple debit retries failed. Please re-authorize your UPI AutoPay mandate.",
              category: "MANDATE",
              read: false,
              actionRoute: "mandates",
              createdAt: FieldValue.serverTimestamp(),
              updatedAt: FieldValue.serverTimestamp(),
            });
          } else if (event.event === "subscription.cancelled") {
            await subDoc.ref.update({
              status: "CANCELLED",
              autoRenew: false,
              cancelAtPeriodEnd: true,
              updatedAt: FieldValue.serverTimestamp(),
            });
            if (subData.mandateId) {
              await db
                .collection("payment_mandates")
                .doc(String(subData.mandateId))
                .update({
                  status: "REVOKED",
                  updatedAt: FieldValue.serverTimestamp(),
                });
            }
            await db.collection("notifications").add({
              userId: subData.userId,
              title: "AutoPay Mandate Revoked",
              body: `${subData.planName} recurring billing has been cancelled.`,
              category: "MANDATE",
              read: false,
              actionRoute: "subscription",
              createdAt: FieldValue.serverTimestamp(),
              updatedAt: FieldValue.serverTimestamp(),
            });
          }
        }
      }

      res.json({ received: true });
    } catch (err: unknown) {
      const message = err instanceof Error ? err.message : "Webhook error";
      res.status(500).json({ error: message });
    }
  }
);

// 6. Customer Mandate Pause / Resume / Revoke
app.post("/v1/mandates/action", async (req: Request, res: Response) => {
  try {
    const user = await verifyBearerUser(req);
    const { mandateId, subscriptionId, action } = req.body as {
      mandateId?: string;
      subscriptionId?: string;
      action?: "PAUSE" | "RESUME" | "REVOKE";
    };

    if (!mandateId || !subscriptionId || !action) {
      res.status(400).json({ error: "mandateId, subscriptionId, and action required." });
      return;
    }

    const subRef = db.collection("subscriptions").doc(subscriptionId);
    const subSnap = await subRef.get();
    if (!subSnap.exists || subSnap.data()!.userId !== user.uid) {
      res.status(403).json({ error: "Unauthorized subscription access." });
      return;
    }

    const subData = subSnap.data()!;
    const { client: razorpay } = await getRazorpayClient();
    const rzpSubId = String(subData.razorpaySubscriptionId || "");

    if (rzpSubId) {
      if (action === "PAUSE") {
        await razorpay.subscriptions.pause(rzpSubId, { pause_at: "now" });
      } else if (action === "RESUME") {
        await razorpay.subscriptions.resume(rzpSubId, { resume_at: "now" });
      } else if (action === "REVOKE") {
        await razorpay.subscriptions.cancel(rzpSubId, false);
      }
    }

    const mandateStatus =
      action === "PAUSE" ? "PAUSED" : action === "RESUME" ? "ACTIVE" : "REVOKED";
    await db.collection("payment_mandates").doc(mandateId).update({
      status: mandateStatus,
      updatedAt: FieldValue.serverTimestamp(),
    });

    if (action === "REVOKE") {
      await subRef.update({
        status: "CANCELLED",
        autoRenew: false,
        cancelAtPeriodEnd: true,
        updatedAt: FieldValue.serverTimestamp(),
      });
    } else {
      await subRef.update({
        status: action === "PAUSE" ? "PAUSED" : "ACTIVE",
        updatedAt: FieldValue.serverTimestamp(),
      });
    }

    res.json({ ok: true, message: `Mandate ${mandateStatus.toLowerCase()}.` });
  } catch (err: unknown) {
    const message = err instanceof Error ? err.message : "Mandate action failed";
    res.status(500).json({ error: message });
  }
});

// 7. Scheduled / Admin Renewal Reminders
app.post("/v1/subscriptions/send-renewal-reminders", async (req: Request, res: Response) => {
  try {
    const schedulerSecret = process.env.RENEWAL_SCHEDULER_SECRET || "";
    const providedSecret = String(req.headers["x-scheduler-secret"] || "");
    const authorizedByScheduler = Boolean(schedulerSecret && providedSecret === schedulerSecret);

    if (!authorizedByScheduler) {
      const user = await verifyBearerUser(req);
      if (!(await isAdminUser(user))) {
        res.status(403).json({ error: "Admin or Scheduler authorization required." });
        return;
      }
    }

    const threeDaysAhead = Timestamp.fromDate(new Date(Date.now() + 3 * 24 * 60 * 60 * 1000));
    const activeSubs = await db
      .collection("subscriptions")
      .where("status", "==", "ACTIVE")
      .where("nextBillingDate", "<=", threeDaysAhead)
      .get();

    let notifiedCount = 0;
    for (const subDoc of activeSubs.docs) {
      const sub = subDoc.data();
      if (!sub.autoRenew) continue;
      await db.collection("notifications").add({
        userId: sub.userId,
        title: `Upcoming Renewal: ${sub.planName}`,
        body: `Your ${sub.billingCycle.toLowerCase()} UPI AutoPay debit of ₹${sub.amountInr} is scheduled soon.`,
        category: "MANDATE",
        read: false,
        actionRoute: "mandates",
        createdAt: FieldValue.serverTimestamp(),
        updatedAt: FieldValue.serverTimestamp(),
      });
      notifiedCount += 1;
    }

    res.json({ ok: true, notifiedCount });
  } catch (err: unknown) {
    const message = err instanceof Error ? err.message : "Renewal reminder dispatch failed";
    res.status(500).json({ error: message });
  }
});

// 8. Admin Refund Endpoint
app.post("/v1/admin/refund", async (req: Request, res: Response) => {
  try {
    const user = await verifyBearerUser(req);
    if (!(await isAdminUser(user))) {
      res.status(403).json({ error: "Admin access required." });
      return;
    }
    const { paymentId, amountInr, reason } = req.body as {
      paymentId?: string;
      amountInr?: number;
      reason?: string;
    };
    if (!paymentId || !amountInr) {
      res.status(400).json({ error: "paymentId and amountInr required." });
      return;
    }

    const payRef = db.collection("payments").doc(paymentId);
    const paySnap = await payRef.get();
    if (!paySnap.exists) {
      res.status(404).json({ error: "Payment record not found." });
      return;
    }
    const payData = paySnap.data()!;
    const { client: razorpay } = await getRazorpayClient();

    if (payData.razorpayPaymentId && !String(payData.razorpayPaymentId).startsWith("sbx_")) {
      await razorpay.payments.refund(String(payData.razorpayPaymentId), {
        amount: Math.round(amountInr * 100),
        notes: { reason: reason || "Admin refund" },
      });
    }

    await payRef.update({
      status: "REFUNDED",
      refundAmountInr: amountInr,
      failureReason: reason || "Admin refund",
      updatedAt: FieldValue.serverTimestamp(),
    });

    if (payData.invoiceId) {
      await db.collection("invoices").doc(payData.invoiceId).update({
        status: "REFUNDED",
        updatedAt: FieldValue.serverTimestamp(),
      });
    }

    res.json({ ok: true, message: "Refund processed." });
  } catch (err: unknown) {
    const message = err instanceof Error ? err.message : "Refund failed";
    res.status(500).json({ error: message });
  }
});

async function activateVerifiedQrOrder(params: {
  orderId: string;
  razorpayPaymentId: string;
}): Promise<{ invoiceNumber: string }> {
  const { orderId, razorpayPaymentId } = params;
  const orderRef = db.collection("payment_orders").doc(orderId);

  return db.runTransaction(async (tx) => {
    const orderSnap = await tx.get(orderRef);
    if (!orderSnap.exists) {
      throw new Error("Payment order not found.");
    }
    const orderData = orderSnap.data()!;
    if (orderData.status === "PAID") {
      return { invoiceNumber: "ALREADY_ISSUED" };
    }

    const dupPay = await tx.get(
      db.collection("payments").where("razorpayPaymentId", "==", razorpayPaymentId).limit(1)
    );
    if (!dupPay.empty) {
      return { invoiceNumber: "ALREADY_CAPTURED" };
    }

    const nextPeriodEnd = computeNextPeriodEnd(String(orderData.billingCycle || "MONTHLY"));
    const subRef = db.collection("subscriptions").doc();
    const payRef = db.collection("payments").doc();
    const invRef = db.collection("invoices").doc();
    const notifRef = db.collection("notifications").doc();
    const userRef = db.collection("users").doc(String(orderData.userId));

    const totalInr = Number(orderData.amountInr || 0);
    const subtotalInr = Number(orderData.subtotalInr ?? Math.round((totalInr * 100) / 118));
    const taxInr = Number(orderData.taxInr ?? totalInr - subtotalInr);
    const invNumber = `PC-${new Date().getFullYear()}-${invRef.id.slice(0, 6).toUpperCase()}`;

    tx.set(subRef, {
      userId: orderData.userId,
      userEmail: orderData.userEmail,
      userName: orderData.userName,
      planId: orderData.planId,
      planCode: orderData.planCode,
      planName: orderData.planName,
      billingCycle: orderData.billingCycle,
      amountInr: totalInr,
      status: "ACTIVE",
      autoRenew: false, // One-time UPI QR payment NEVER auto-enables AutoPay
      cancelAtPeriodEnd: false,
      startDate: FieldValue.serverTimestamp(),
      currentPeriodEnd: nextPeriodEnd,
      nextBillingDate: nextPeriodEnd,
      createdAt: FieldValue.serverTimestamp(),
      updatedAt: FieldValue.serverTimestamp(),
    });

    tx.set(payRef, {
      userId: orderData.userId,
      subscriptionId: subRef.id,
      orderId,
      invoiceId: invRef.id,
      planName: orderData.planName,
      amountInr: totalInr,
      currency: "INR",
      paymentMethod: "UPI_QR",
      razorpayOrderId: orderData.razorpayOrderId || "",
      razorpayPaymentId,
      status: "CAPTURED",
      paidAt: FieldValue.serverTimestamp(),
      createdAt: FieldValue.serverTimestamp(),
      updatedAt: FieldValue.serverTimestamp(),
    });

    tx.set(invRef, {
      invoiceNumber: invNumber,
      userId: orderData.userId,
      customerName: orderData.userName,
      customerEmail: orderData.userEmail,
      subscriptionId: subRef.id,
      paymentId: payRef.id,
      planName: orderData.planName,
      billingCycle: orderData.billingCycle,
      paymentMethod: "UPI_QR",
      paymentReference: razorpayPaymentId,
      orderRef: orderData.orderRef,
      subtotalInr,
      taxInr,
      totalInr,
      currency: "INR",
      status: "PAID",
      issuedAt: FieldValue.serverTimestamp(),
      createdAt: FieldValue.serverTimestamp(),
      updatedAt: FieldValue.serverTimestamp(),
    });

    tx.update(orderRef, {
      status: "PAID",
      razorpayPaymentId,
      subscriptionId: subRef.id,
      invoiceId: invRef.id,
      paidAt: FieldValue.serverTimestamp(),
      updatedAt: FieldValue.serverTimestamp(),
    });

    tx.update(userRef, {
      membershipTier: orderData.planCode,
      membershipStatus: "ACTIVE",
      activePlanId: orderData.planId,
      activeSubscriptionId: subRef.id,
      updatedAt: FieldValue.serverTimestamp(),
    });

    tx.set(notifRef, {
      userId: orderData.userId,
      title: `${orderData.planName} Activated (UPI QR)`,
      body: `Verified UPI QR payment of ₹${totalInr} received. Receipt ${invNumber} is ready. Note: One-time QR does not enable AutoPay.`,
      category: "MEMBERSHIP",
      read: false,
      actionRoute: "payments",
      createdAt: FieldValue.serverTimestamp(),
      updatedAt: FieldValue.serverTimestamp(),
    });

    return { invoiceNumber: invNumber };
  });
}

async function activateVerifiedSubscription(params: {
  subscriptionId: string;
  razorpayPaymentId: string;
}) {
  const { subscriptionId, razorpayPaymentId } = params;
  const subRef = db.collection("subscriptions").doc(subscriptionId);

  await db.runTransaction(async (tx) => {
    const subSnap = await tx.get(subRef);
    if (!subSnap.exists) return;
    const subData = subSnap.data()!;

    const dupPay = await tx.get(
      db.collection("payments").where("razorpayPaymentId", "==", razorpayPaymentId).limit(1)
    );
    if (!dupPay.empty) return;

    const nextPeriodEnd = computeNextPeriodEnd(String(subData.billingCycle || "MONTHLY"));
    const payRef = db.collection("payments").doc();
    const invRef = db.collection("invoices").doc();
    const notifRef = db.collection("notifications").doc();
    const totalInr = Number(subData.amountInr || 0);
    const subtotalInr = Math.round((totalInr * 100) / 118);
    const taxInr = totalInr - subtotalInr;
    const invNumber = `PC-${new Date().getFullYear()}-${invRef.id.slice(0, 6).toUpperCase()}`;

    tx.update(subRef, {
      status: "ACTIVE",
      autoRenew: true,
      cancelAtPeriodEnd: false,
      startDate: subData.startDate || FieldValue.serverTimestamp(),
      currentPeriodEnd: nextPeriodEnd,
      nextBillingDate: nextPeriodEnd,
      updatedAt: FieldValue.serverTimestamp(),
    });

    if (subData.mandateId) {
      tx.update(db.collection("payment_mandates").doc(String(subData.mandateId)), {
        status: "ACTIVE",
        retryCount: 0,
        lastFailureReason: "",
        lastDebitAt: FieldValue.serverTimestamp(),
        nextDebitAt: nextPeriodEnd,
        updatedAt: FieldValue.serverTimestamp(),
      });
    }

    tx.set(payRef, {
      userId: subData.userId,
      subscriptionId,
      mandateId: subData.mandateId || "",
      invoiceId: invRef.id,
      planName: subData.planName,
      amountInr: totalInr,
      currency: "INR",
      paymentMethod: "UPI_AUTOPAY",
      razorpayPaymentId,
      status: "CAPTURED",
      paidAt: FieldValue.serverTimestamp(),
      createdAt: FieldValue.serverTimestamp(),
      updatedAt: FieldValue.serverTimestamp(),
    });

    tx.set(invRef, {
      invoiceNumber: invNumber,
      userId: subData.userId,
      customerName: subData.userName,
      customerEmail: subData.userEmail,
      subscriptionId,
      paymentId: payRef.id,
      planName: subData.planName,
      billingCycle: subData.billingCycle,
      paymentMethod: "UPI_AUTOPAY",
      paymentReference: razorpayPaymentId,
      subtotalInr,
      taxInr,
      totalInr,
      currency: "INR",
      status: "PAID",
      issuedAt: FieldValue.serverTimestamp(),
      createdAt: FieldValue.serverTimestamp(),
      updatedAt: FieldValue.serverTimestamp(),
    });

    tx.update(db.collection("users").doc(String(subData.userId)), {
      membershipTier: subData.planCode,
      membershipStatus: "ACTIVE",
      activePlanId: subData.planId,
      activeSubscriptionId: subscriptionId,
      updatedAt: FieldValue.serverTimestamp(),
    });

    tx.set(notifRef, {
      userId: subData.userId,
      title: `${subData.planName} AutoPay Verified`,
      body: `Verified recurring debit of ₹${totalInr} captured. Receipt ${invNumber} is available.`,
      category: "MEMBERSHIP",
      read: false,
      actionRoute: "payments",
      createdAt: FieldValue.serverTimestamp(),
      updatedAt: FieldValue.serverTimestamp(),
    });
  });
}

export const api = onRequest({ region: "us-central1" }, app);
