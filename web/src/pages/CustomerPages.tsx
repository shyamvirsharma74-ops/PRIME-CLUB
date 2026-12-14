import React, { useEffect, useState } from "react";
import { Link, useNavigate } from "react-router-dom";
import {
  addDoc,
  collection,
  doc,
  serverTimestamp,
  setDoc,
  Timestamp,
  updateDoc,
} from "firebase/firestore";
import { User } from "firebase/auth";
import {
  db,
  FUNCTIONS_BASE_URL,
  isLivePaymentConfigured,
  RAZORPAY_KEY_ID,
} from "../firebase";
import {
  buildUpiUri,
  formatDate,
  formatInr,
  Invoice,
  MembershipPlan,
  PaymentMandate,
  PaymentOrder,
  PaymentRecord,
  PlatformSetting,
  Subscription,
  UserProfile,
} from "../types";
import { UpiQrCard } from "../components/UpiQrCard";

export function HomePage({
  plans,
  settings,
  user,
}: {
  plans: MembershipPlan[];
  settings: PlatformSetting;
  user: User | null;
}) {
  const featured = plans.filter((p) => p.active).slice(0, 3);
  return (
    <div style={{ display: "grid", gap: 36, padding: "40px 0" }}>
      <section className="glass-card featured" style={{ padding: 40 }}>
        <span className="badge">LUXURY PRIVATE MEMBERSHIP</span>
        <h1
          className="font-display"
          style={{ fontSize: "clamp(2rem, 5vw, 3.6rem)", margin: "14px 0 8px", color: "#f3d579" }}
        >
          {settings.brandName}
        </h1>
        <p style={{ color: "#d4af37", letterSpacing: "0.2em", fontSize: 13, margin: 0 }}>
          {settings.tagline}
        </p>
        <p style={{ color: "#b8b0a2", maxWidth: 680, lineHeight: 1.7, marginTop: 16 }}>
          An international sanctuary of curated hospitality, global lounge privileges, bespoke concierge
          execution, instant dynamic UPI QR payments, and recurring UPI AutoPay across web and Android.
        </p>
        <div style={{ display: "flex", gap: 12, flexWrap: "wrap", marginTop: 24 }}>
          <Link to="/plans" className="btn-gold">
            Explore Membership Plans
          </Link>
          <Link to={user ? "/dashboard" : "/register"} className="btn-outline">
            {user ? "Open Member Dashboard" : "Join PRIME CLUB"}
          </Link>
        </div>
      </section>

      <section className="grid-3">
        {featured.map((plan) => (
          <div key={plan.id} className={`glass-card ${plan.featured ? "featured" : ""}`}>
            <span className="badge">PRIME {plan.code}</span>
            <h3 className="font-display" style={{ margin: "12px 0 6px" }}>{plan.name}</h3>
            <p style={{ color: "#b8b0a2", fontSize: 14, minHeight: 40 }}>{plan.tagline}</p>
            <div style={{ fontSize: 28, fontWeight: 700, color: "#f3d579", margin: "12px 0" }}>
              {formatInr(plan.priceInr)}
              <span style={{ fontSize: 13, color: "#b8b0a2", fontWeight: 400 }}>
                {" "}
                / {plan.billingCycle.toLowerCase()}
              </span>
            </div>
            <Link to="/plans" className="btn-outline" style={{ width: "100%" }}>
              Select {plan.name}
            </Link>
          </div>
        ))}
      </section>
    </div>
  );
}

export function AboutPage({ settings }: { settings: PlatformSetting }) {
  return (
    <div style={{ padding: "36px 0", display: "grid", gap: 24 }}>
      <div className="glass-card featured">
        <span className="badge">HERITAGE & VISION</span>
        <h1 className="font-display" style={{ color: "#f3d579" }}>About {settings.brandName}</h1>
        <p style={{ color: "#b8b0a2", lineHeight: 1.75 }}>
          Founded for discerning executives, founders, and global travelers, PRIME CLUB bridges
          invitational luxury hospitality with modern digital subscription infrastructure. Every
          member receives unified access across Android and Web, supporting both instant dynamic
          UPI QR orders and recurring UPI AutoPay mandates with verified digital GST receipts.
        </p>
      </div>
      <div className="grid-3">
        <div className="glass-card">
          <h3 className="font-display" style={{ color: "#d4af37" }}>Dynamic UPI QR</h3>
          <p style={{ color: "#b8b0a2" }}>Unique per-order UPI QR codes with verified backend capture and instant digital receipts.</p>
        </div>
        <div className="glass-card">
          <h3 className="font-display" style={{ color: "#d4af37" }}>UPI AutoPay</h3>
          <p style={{ color: "#b8b0a2" }}>Dedicated recurring mandates via Google Pay, PhonePe, Paytm, and BHIM with instant revocation.</p>
        </div>
        <div className="glass-card">
          <h3 className="font-display" style={{ color: "#d4af37" }}>24/7 Concierge</h3>
          <p style={{ color: "#b8b0a2" }}>Dedicated private desk reachable at {settings.conciergePhone}.</p>
        </div>
      </div>
    </div>
  );
}

export function MembershipPlansPage({
  plans,
  user,
  subscriptions,
  settings,
  onNotify,
}: {
  plans: MembershipPlan[];
  user: User | null;
  subscriptions: Subscription[];
  settings: PlatformSetting;
  onNotify: (msg: string) => void;
}) {
  const navigate = useNavigate();
  const [cycle, setCycle] = useState<"MONTHLY" | "YEARLY">("MONTHLY");
  const [qrSummaryPlan, setQrSummaryPlan] = useState<MembershipPlan | null>(null);
  const [activeQrOrder, setActiveQrOrder] = useState<PaymentOrder | null>(null);
  const [utrInput, setUtrInput] = useState("");
  const [autoPayPlan, setAutoPayPlan] = useState<MembershipPlan | null>(null);
  const [upiId, setUpiId] = useState("");
  const [upiApp, setUpiApp] = useState("GPAY");
  const [busy, setBusy] = useState(false);

  const activeSub = subscriptions.find((s) => s.status === "ACTIVE");
  const visiblePlans = plans.filter((p) => p.active && p.billingCycle === cycle);
  const qrEnabled = settings.qrPaymentsEnabled !== false;
  const autoPayEnabled = settings.upiAutoPayEnabled !== false;

  async function handleGenerateQrOrder(plan: MembershipPlan) {
    if (!user) {
      navigate("/login");
      return;
    }
    if (!qrEnabled) {
      onNotify("Dynamic UPI QR payments are currently disabled by administrator.");
      return;
    }
    setBusy(true);
    try {
      if (isLivePaymentConfigured) {
        const token = await user.getIdToken();
        const resp = await fetch(`${FUNCTIONS_BASE_URL}/v1/orders/create`, {
          method: "POST",
          headers: {
            "Content-Type": "application/json",
            Authorization: `Bearer ${token}`,
          },
          body: JSON.stringify({ planId: plan.id }),
        });
        const data = await resp.json();
        if (!resp.ok) throw new Error(data.error || "Unable to create QR order");
        const orderObj: PaymentOrder = {
          id: data.orderId,
          orderRef: data.orderRef,
          userId: user.uid,
          userName: user.displayName || "Prime Member",
          userEmail: user.email || "member@primeclub.luxury",
          planId: plan.id,
          planCode: plan.code,
          planName: plan.name,
          billingCycle: plan.billingCycle,
          subtotalInr: Math.round((plan.priceInr * 100) / 118),
          taxInr: plan.priceInr - Math.round((plan.priceInr * 100) / 118),
          amountInr: plan.priceInr,
          currency: "INR",
          merchantUpiId: data.merchantUpiId,
          upiUri: data.upiUri,
          paymentMethod: "UPI_QR",
          razorpayOrderId: data.razorpayOrderId,
          razorpayQrId: data.razorpayQrId,
          status: "QR_GENERATED",
        };
        setActiveQrOrder(orderObj);
        setQrSummaryPlan(null);
      } else {
        const orderRefDoc = doc(collection(db, "payment_orders"));
        const orderRefCode = `PCORD-${orderRefDoc.id.slice(0, 8).toUpperCase()}`;
        const merchantVpa = settings.merchantUpiId || "primeclub@okaxis";
        const merchantName = settings.merchantDisplayName || settings.brandName || "PRIME CLUB";
        const upiUri = buildUpiUri({
          merchantUpiId: merchantVpa,
          merchantDisplayName: merchantName,
          amountInr: plan.priceInr,
          orderRef: orderRefCode,
          note: `${plan.name} ${plan.billingCycle}`,
        });
        const subtotalInr = Math.round((plan.priceInr * 100) / 118);
        const taxInr = plan.priceInr - subtotalInr;
        const expiresAt = Timestamp.fromDate(new Date(Date.now() + 20 * 60 * 1000));

        await setDoc(orderRefDoc, {
          orderRef: orderRefCode,
          userId: user.uid,
          userName: user.displayName || "Prime Member",
          userEmail: user.email || "member@primeclub.luxury",
          planId: plan.id,
          planCode: plan.code,
          planName: plan.name,
          billingCycle: plan.billingCycle,
          subtotalInr,
          taxInr,
          amountInr: plan.priceInr,
          currency: "INR",
          merchantUpiId: merchantVpa,
          upiUri,
          paymentMethod: "UPI_QR",
          status: "QR_GENERATED",
          expiresAt,
          createdAt: serverTimestamp(),
          updatedAt: serverTimestamp(),
        });

        setActiveQrOrder({
          id: orderRefDoc.id,
          orderRef: orderRefCode,
          userId: user.uid,
          userName: user.displayName || "Prime Member",
          userEmail: user.email || "member@primeclub.luxury",
          planId: plan.id,
          planCode: plan.code,
          planName: plan.name,
          billingCycle: plan.billingCycle,
          subtotalInr,
          taxInr,
          amountInr: plan.priceInr,
          currency: "INR",
          merchantUpiId: merchantVpa,
          upiUri,
          paymentMethod: "UPI_QR",
          status: "QR_GENERATED",
          expiresAt,
        });
        setQrSummaryPlan(null);
      }
    } catch (err) {
      onNotify(err instanceof Error ? err.message : "Failed to generate QR order");
    } finally {
      setBusy(false);
    }
  }

  async function handleVerifyOrSubmitQr(e: React.FormEvent) {
    e.preventDefault();
    if (!user || !activeQrOrder) return;
    setBusy(true);
    try {
      if (isLivePaymentConfigured) {
        const token = await user.getIdToken();
        const resp = await fetch(`${FUNCTIONS_BASE_URL}/v1/orders/verify`, {
          method: "POST",
          headers: {
            "Content-Type": "application/json",
            Authorization: `Bearer ${token}`,
          },
          body: JSON.stringify({ orderId: activeQrOrder.id }),
        });
        const data = await resp.json();
        if (!resp.ok) throw new Error(data.error || "Payment not yet captured");
        onNotify(`Payment verified! Invoice ${data.invoiceNumber} is ready.`);
        setActiveQrOrder(null);
        navigate("/membership");
      } else {
        const utr = utrInput.trim().toUpperCase();
        if (utr.length < 8) {
          onNotify("Enter a valid 12-digit UPI UTR / Reference ID.");
          return;
        }
        await updateDoc(doc(db, "payment_orders", activeQrOrder.id), {
          utrReference: utr,
          status: "VERIFICATION_PENDING",
          updatedAt: serverTimestamp(),
        });
        onNotify(
          `UTR ${utr} submitted for order ${activeQrOrder.orderRef}. Membership activates once verified.`
        );
        setActiveQrOrder(null);
        setUtrInput("");
        navigate("/payments");
      }
    } catch (err) {
      onNotify(err instanceof Error ? err.message : "Verification failed");
    } finally {
      setBusy(false);
    }
  }

  async function handleAutoPayCheckout(e: React.FormEvent) {
    e.preventDefault();
    if (!user) {
      navigate("/login");
      return;
    }
    if (!autoPayPlan) return;
    if (!upiId.includes("@")) {
      onNotify("Please enter a valid UPI ID (e.g. member@okicici).");
      return;
    }

    setBusy(true);
    try {
      if (isLivePaymentConfigured) {
        const token = await user.getIdToken();
        const resp = await fetch(`${FUNCTIONS_BASE_URL}/v1/subscriptions/create`, {
          method: "POST",
          headers: {
            "Content-Type": "application/json",
            Authorization: `Bearer ${token}`,
          },
          body: JSON.stringify({
            planId: autoPayPlan.id,
            upiId: upiId.trim().toLowerCase(),
            upiApp,
          }),
        });
        const data = await resp.json();
        if (!resp.ok) throw new Error(data.error || "Checkout initialization failed");

        const rzp = (window as unknown as { Razorpay?: new (opts: Record<string, unknown>) => { open: () => void } }).Razorpay;
        if (rzp) {
          const checkout = new rzp({
            key: settings.razorpayPublicKeyId || RAZORPAY_KEY_ID,
            subscription_id: data.razorpaySubscriptionId,
            name: "PRIME CLUB",
            description: `${autoPayPlan.name} (${autoPayPlan.billingCycle})`,
            handler: async (rzpResponse: Record<string, string>) => {
              await fetch(`${FUNCTIONS_BASE_URL}/v1/subscriptions/verify`, {
                method: "POST",
                headers: {
                  "Content-Type": "application/json",
                  Authorization: `Bearer ${token}`,
                },
                body: JSON.stringify({
                  subscriptionId: data.subscriptionId,
                  razorpayPaymentId: rzpResponse.razorpay_payment_id,
                  razorpaySubscriptionId: rzpResponse.razorpay_subscription_id,
                  razorpaySignature: rzpResponse.razorpay_signature,
                }),
              });
              onNotify("Payment verified and AutoPay membership activated.");
              navigate("/membership");
            },
          });
          checkout.open();
        } else if (data.shortUrl) {
          window.open(data.shortUrl, "_blank", "noopener,noreferrer");
        }
      } else {
        const subRef = doc(collection(db, "subscriptions"));
        const mandateRef = doc(collection(db, "payment_mandates"));

        await setDoc(subRef, {
          userId: user.uid,
          userEmail: user.email || "member@primeclub.luxury",
          userName: user.displayName || "Prime Member",
          planId: autoPayPlan.id,
          planCode: autoPayPlan.code,
          planName: autoPayPlan.name,
          billingCycle: autoPayPlan.billingCycle,
          amountInr: autoPayPlan.priceInr,
          status: "PENDING",
          mandateId: mandateRef.id,
          autoRenew: true,
          cancelAtPeriodEnd: false,
          createdAt: serverTimestamp(),
          updatedAt: serverTimestamp(),
        });

        await setDoc(mandateRef, {
          userId: user.uid,
          subscriptionId: subRef.id,
          planName: autoPayPlan.name,
          upiId: upiId.trim().toLowerCase(),
          upiApp,
          maxAmountInr: autoPayPlan.priceInr,
          frequency: autoPayPlan.billingCycle,
          status: "PENDING_AUTH",
          retryCount: 0,
          createdAt: serverTimestamp(),
          updatedAt: serverTimestamp(),
        });

        onNotify(
          "Sandbox AutoPay mandate created as PENDING_AUTH. Paid activation requires verified backend/admin confirmation."
        );
        setAutoPayPlan(null);
        navigate("/autopay");
      }
    } catch (err) {
      onNotify(err instanceof Error ? err.message : "Failed to initialize UPI AutoPay");
    } finally {
      setBusy(false);
    }
  }

  return (
    <div style={{ padding: "36px 0", display: "grid", gap: 24 }}>
      <div style={{ display: "flex", justifyContent: "space-between", flexWrap: "wrap", gap: 16, alignItems: "center" }}>
        <div>
          <h1 className="font-display" style={{ margin: 0, color: "#f3d579" }}>Membership Plans</h1>
          <p style={{ color: "#b8b0a2", margin: "6px 0 0" }}>
            {isLivePaymentConfigured
              ? "Live Razorpay UPI QR & UPI AutoPay Active"
              : "Test Sandbox Mode — Never activates paid membership without verified confirmation"}
          </p>
        </div>
        <div style={{ display: "flex", gap: 8 }}>
          <button
            className={cycle === "MONTHLY" ? "btn-gold" : "btn-outline"}
            onClick={() => setCycle("MONTHLY")}
          >
            Monthly
          </button>
          <button
            className={cycle === "YEARLY" ? "btn-gold" : "btn-outline"}
            onClick={() => setCycle("YEARLY")}
          >
            Yearly (Save 2 Months)
          </button>
        </div>
      </div>

      <div className="grid-3">
        {visiblePlans.map((plan) => {
          const isCurrent = activeSub?.planId === plan.id;
          return (
            <div key={plan.id} className={`glass-card ${plan.featured ? "featured" : ""}`}>
              <div style={{ display: "flex", justifyContent: "space-between" }}>
                <span className="badge">PRIME {plan.code}</span>
                {isCurrent && <span className="badge active">ACTIVE</span>}
              </div>
              <h2 className="font-display" style={{ margin: "12px 0 6px" }}>{plan.name}</h2>
              <p style={{ color: "#b8b0a2", fontSize: 14 }}>{plan.tagline}</p>
              <div style={{ fontSize: 32, fontWeight: 700, color: "#f3d579", margin: "16px 0" }}>
                {formatInr(plan.priceInr)}
                <span style={{ fontSize: 14, color: "#b8b0a2" }}> / {plan.billingCycle.toLowerCase()}</span>
              </div>
              <ul style={{ paddingLeft: 18, color: "#f4efe6", lineHeight: 1.8 }}>
                {plan.features.map((f, i) => (
                  <li key={i}>{f}</li>
                ))}
              </ul>
              <div style={{ display: "grid", gap: 10, marginTop: 16 }}>
                <button
                  className="btn-gold"
                  style={{ width: "100%" }}
                  disabled={isCurrent || !qrEnabled}
                  onClick={() => {
                    setAutoPayPlan(null);
                    setActiveQrOrder(null);
                    setQrSummaryPlan(plan);
                  }}
                >
                  {isCurrent
                    ? "Current Plan"
                    : qrEnabled
                    ? "Pay via Dynamic UPI QR"
                    : "UPI QR Disabled by Admin"}
                </button>
                <button
                  className="btn-outline"
                  style={{ width: "100%" }}
                  disabled={isCurrent || !autoPayEnabled}
                  onClick={() => {
                    setQrSummaryPlan(null);
                    setActiveQrOrder(null);
                    setAutoPayPlan(plan);
                  }}
                >
                  {autoPayEnabled ? "Enable AutoPay (Recurring Mandate)" : "AutoPay Disabled"}
                </button>
              </div>
            </div>
          );
        })}
      </div>

      {qrSummaryPlan && (
        <div className="glass-card featured" style={{ maxWidth: 580 }}>
          <span className="badge">ONE-TIME UPI QR CHECKOUT</span>
          <h3 className="font-display" style={{ color: "#f3d579", margin: "10px 0 6px" }}>
            {qrSummaryPlan.name} ({qrSummaryPlan.billingCycle})
          </h3>
          <p style={{ color: "#b8b0a2", fontSize: 14 }}>
            Merchant UPI: <span className="font-mono">{settings.merchantUpiId || "primeclub@okaxis"}</span>
          </p>
          <div style={{ borderTop: "1px solid #28241c", borderBottom: "1px solid #28241c", padding: "12px 0", display: "grid", gap: 6 }}>
            <div style={{ display: "flex", justifyContent: "space-between", color: "#b8b0a2" }}>
              <span>Membership Fee (Excl. GST)</span>
              <span>{formatInr(Math.round((qrSummaryPlan.priceInr * 100) / 118))}</span>
            </div>
            <div style={{ display: "flex", justifyContent: "space-between", color: "#b8b0a2" }}>
              <span>GST ({settings.gstPercentage || 18}% Included)</span>
              <span>{formatInr(qrSummaryPlan.priceInr - Math.round((qrSummaryPlan.priceInr * 100) / 118))}</span>
            </div>
            <div style={{ display: "flex", justifyContent: "space-between", color: "#f3d579", fontWeight: 700 }}>
              <span>Total Payable via UPI QR</span>
              <span>{formatInr(qrSummaryPlan.priceInr)}</span>
            </div>
          </div>
          <p style={{ color: "#f5a623", fontSize: 13 }}>
            Note: Scanning a one-time UPI QR covers this term only and does NOT enable recurring AutoPay.
          </p>
          <div style={{ display: "flex", gap: 10 }}>
            <button
              className="btn-gold"
              disabled={busy}
              onClick={() => handleGenerateQrOrder(qrSummaryPlan)}
            >
              {busy ? "Generating Order..." : "Generate Unique Order QR"}
            </button>
            <button className="btn-outline" onClick={() => setQrSummaryPlan(null)}>
              Cancel
            </button>
          </div>
        </div>
      )}

      {activeQrOrder && (
        <div style={{ maxWidth: 520, display: "grid", gap: 16 }}>
          <UpiQrCard
            upiUri={activeQrOrder.upiUri}
            orderRef={activeQrOrder.orderRef}
            amountInr={activeQrOrder.amountInr}
            merchantUpiId={activeQrOrder.merchantUpiId}
          />
          <form onSubmit={handleVerifyOrSubmitQr} className="glass-card" style={{ display: "grid", gap: 12 }}>
            <p style={{ color: "#f5a623", fontSize: 13, margin: 0 }}>
              One-time QR payments never enable AutoPay. Your membership activates only after backend
              gateway verification (or verified admin confirmation in Sandbox mode).
            </p>
            {!isLivePaymentConfigured && (
              <label style={{ fontSize: 13, color: "#b8b0a2" }}>
                12-Digit UPI UTR / Transaction Reference
                <input
                  className="input"
                  placeholder="e.g. 431209876543"
                  value={utrInput}
                  onChange={(e) => setUtrInput(e.target.value.toUpperCase())}
                  required
                  style={{ marginTop: 6 }}
                />
              </label>
            )}
            <div style={{ display: "flex", gap: 10 }}>
              <button type="submit" className="btn-gold" disabled={busy}>
                {busy
                  ? "Checking..."
                  : isLivePaymentConfigured
                  ? "Verify Gateway Payment"
                  : "Submit UTR for Verification"}
              </button>
              <button type="button" className="btn-outline" onClick={() => setActiveQrOrder(null)}>
                Close
              </button>
            </div>
          </form>
        </div>
      )}

      {autoPayPlan && (
        <div className="glass-card featured">
          <span className="badge">RECURRING UPI AUTOPAY MANDATE</span>
          <h3 className="font-display" style={{ color: "#f3d579", marginTop: 10 }}>
            Enable AutoPay — {autoPayPlan.name} ({formatInr(autoPayPlan.priceInr)} / {autoPayPlan.billingCycle.toLowerCase()})
          </h3>
          <p style={{ color: "#b8b0a2", fontSize: 13 }}>
            Creates an official recurring UPI AutoPay mandate through Razorpay Subscriptions—separate from one-time UPI QR payments.
          </p>
          <form onSubmit={handleAutoPayCheckout} style={{ display: "grid", gap: 12, maxWidth: 480 }}>
            <label style={{ fontSize: 13, color: "#b8b0a2" }}>
              Preferred UPI App
              <select className="input" value={upiApp} onChange={(e) => setUpiApp(e.target.value)} style={{ marginTop: 6 }}>
                <option value="GPAY">Google Pay</option>
                <option value="PHONEPE">PhonePe</option>
                <option value="PAYTM">Paytm</option>
                <option value="BHIM">BHIM UPI</option>
              </select>
            </label>
            <label style={{ fontSize: 13, color: "#b8b0a2" }}>
              UPI ID / VPA
              <input
                className="input"
                placeholder="member@okicici"
                value={upiId}
                onChange={(e) => setUpiId(e.target.value)}
                required
                style={{ marginTop: 6 }}
              />
            </label>
            <div style={{ display: "flex", gap: 10 }}>
              <button type="submit" className="btn-gold" disabled={busy}>
                {busy ? "Processing..." : "Create Recurring Mandate"}
              </button>
              <button type="button" className="btn-outline" onClick={() => setAutoPayPlan(null)}>
                Cancel
              </button>
            </div>
          </form>
        </div>
      )}
    </div>
  );
}

export function AuthPortalPage({
  mode,
  onGoogleLogin,
}: {
  mode: "login" | "register";
  onGoogleLogin: () => Promise<void>;
}) {
  return (
    <div style={{ padding: "52px 0", maxWidth: 520, margin: "0 auto" }}>
      <div className="glass-card featured" style={{ textAlign: "center" }}>
        <span className="badge">{mode === "register" ? "NEW MEMBER ENROLLMENT" : "MEMBER SIGN-IN"}</span>
        <h1 className="font-display" style={{ color: "#f3d579", marginTop: 14 }}>
          {mode === "register" ? "Join PRIME CLUB" : "Welcome Back"}
        </h1>
        <p style={{ color: "#b8b0a2", lineHeight: 1.6 }}>
          Authenticate securely with your Google account—the exact same Firebase Authentication
          identity synced with the PRIME CLUB Android app.
        </p>
        <button className="btn-gold" style={{ width: "100%", marginTop: 18 }} onClick={onGoogleLogin}>
          Continue with Google
        </button>
        <p style={{ fontSize: 13, color: "#b8b0a2", marginTop: 16 }}>
          {mode === "register" ? (
            <>
              Already a member? <Link to="/login" style={{ color: "#f3d579" }}>Login here</Link>
            </>
          ) : (
            <>
              New to PRIME CLUB? <Link to="/register" style={{ color: "#f3d579" }}>Register here</Link>
            </>
          )}
        </p>
      </div>
    </div>
  );
}

export function CustomerDashboardPage({
  profile,
  subscriptions,
  mandates,
  payments,
}: {
  profile: UserProfile | null;
  subscriptions: Subscription[];
  mandates: PaymentMandate[];
  payments: PaymentRecord[];
}) {
  const activeSub = subscriptions.find((s) => s.status === "ACTIVE") || subscriptions[0];
  return (
    <div style={{ padding: "36px 0", display: "grid", gap: 24 }}>
      <div className="glass-card featured">
        <span className="badge">{profile?.membershipStatus || "INACTIVE"}</span>
        <h1 className="font-display" style={{ color: "#f3d579", margin: "10px 0 4px" }}>
          {profile?.fullName || "Prime Member"}
        </h1>
        <p className="font-mono" style={{ color: "#d4af37", margin: 0 }}>
          {profile?.memberCode || "PC-MEMBER"} • TIER: {profile?.membershipTier || "NONE"}
        </p>
      </div>
      <div className="grid-3">
        <div className="glass-card">
          <div style={{ fontSize: 12, color: "#b8b0a2" }}>CURRENT SUBSCRIPTION</div>
          <h3 style={{ color: "#f3d579" }}>{activeSub?.planName || "No Active Plan"}</h3>
          <Link to="/membership" className="btn-outline">Manage Membership</Link>
        </div>
        <div className="glass-card">
          <div style={{ fontSize: 12, color: "#b8b0a2" }}>UPI AUTOPAY MANDATES</div>
          <h3 style={{ color: "#f3d579" }}>{mandates.length} Mandate(s)</h3>
          <Link to="/autopay" className="btn-outline">Manage AutoPay</Link>
        </div>
        <div className="glass-card">
          <div style={{ fontSize: 12, color: "#b8b0a2" }}>VERIFIED PAYMENTS</div>
          <h3 style={{ color: "#f3d579" }}>
            {formatInr(payments.filter((p) => p.status === "CAPTURED").reduce((a, b) => a + b.amountInr, 0))}
          </h3>
          <Link to="/invoices" className="btn-outline">Digital Receipts</Link>
        </div>
      </div>
    </div>
  );
}

export function MyMembershipPage({
  subscriptions,
  onCancel,
}: {
  subscriptions: Subscription[];
  onCancel: (sub: Subscription) => Promise<void>;
}) {
  return (
    <div style={{ padding: "36px 0", display: "grid", gap: 20 }}>
      <h1 className="font-display" style={{ color: "#f3d579", margin: 0 }}>My Membership</h1>
      {subscriptions.length === 0 ? (
        <div className="glass-card">
          <p>No subscriptions found.</p>
          <Link to="/plans" className="btn-gold">Choose a Plan</Link>
        </div>
      ) : (
        subscriptions.map((sub) => (
          <div key={sub.id} className="glass-card">
            <div style={{ display: "flex", justifyContent: "space-between", alignItems: "center" }}>
              <h2 className="font-display" style={{ margin: 0 }}>{sub.planName}</h2>
              <span className={`badge ${sub.status === "ACTIVE" ? "active" : sub.status === "PENDING" ? "pending" : "danger"}`}>
                {sub.status}
              </span>
            </div>
            <p style={{ color: "#b8b0a2", marginBottom: 6 }}>
              {formatInr(sub.amountInr)} / {sub.billingCycle} • Valid / Renewal: {formatDate(sub.nextBillingDate || sub.currentPeriodEnd)}
            </p>
            <p style={{ color: sub.autoRenew ? "#2ecc71" : "#f5a623", fontSize: 13, marginTop: 0 }}>
              Billing Mode: {sub.autoRenew ? "Recurring UPI AutoPay Mandate" : "One-Time UPI QR (Manual Renewal)"}
            </p>
            <div style={{ display: "flex", gap: 10, flexWrap: "wrap" }}>
              <Link to="/plans" className="btn-outline">Upgrade / Switch</Link>
              {!sub.autoRenew && (
                <Link to="/plans" className="btn-gold">Enable AutoPay</Link>
              )}
              {["ACTIVE", "PENDING", "PAUSED"].includes(sub.status) && (
                <button className="btn-danger" onClick={() => onCancel(sub)}>
                  Cancel & Revoke Mandate
                </button>
              )}
            </div>
          </div>
        ))
      )}
    </div>
  );
}

export function AutoPayPage({
  mandates,
  onMandateAction,
}: {
  mandates: PaymentMandate[];
  onMandateAction: (m: PaymentMandate, status: "ACTIVE" | "PAUSED" | "REVOKED") => Promise<void>;
}) {
  return (
    <div style={{ padding: "36px 0", display: "grid", gap: 20 }}>
      <div style={{ display: "flex", justifyContent: "space-between", flexWrap: "wrap", gap: 12, alignItems: "center" }}>
        <div>
          <h1 className="font-display" style={{ color: "#f3d579", margin: 0 }}>UPI AutoPay Management</h1>
          <p style={{ color: "#b8b0a2", margin: "6px 0 0", fontSize: 14 }}>
            Note: Scanning a one-time UPI QR does not enable AutoPay. Authorize a recurring mandate on Plans to automate renewals.
          </p>
        </div>
        <Link to="/plans" className="btn-gold">Enable AutoPay</Link>
      </div>

      {mandates.length === 0 ? (
        <div className="glass-card">
          <p>No UPI AutoPay mandates authorized yet.</p>
          <Link to="/plans" className="btn-gold">Authorize Mandate</Link>
        </div>
      ) : (
        mandates.map((m) => (
          <div key={m.id} className="glass-card">
            <div style={{ display: "flex", justifyContent: "space-between", alignItems: "flex-start" }}>
              <div>
                <span className="badge">{m.upiApp}</span>
                <h3 style={{ margin: "8px 0 4px" }}>{m.upiId}</h3>
                <p style={{ color: "#b8b0a2", margin: 0 }}>
                  {m.planName} • Max Cap {formatInr(m.maxAmountInr)} ({m.frequency})
                </p>
                <p style={{ color: "#b8b0a2", fontSize: 13, margin: "4px 0 0" }}>
                  Next Debit: {formatDate(m.nextDebitAt)}
                </p>
              </div>
              <span className={`badge ${m.status === "ACTIVE" ? "active" : ["REVOKED", "FAILED", "CANCELLED"].includes(m.status) ? "danger" : "pending"}`}>
                {m.status}
              </span>
            </div>

            {((m.retryCount || 0) > 0 || m.lastFailureReason) && (
              <div style={{ marginTop: 10, padding: "8px 12px", borderRadius: 10, background: "rgba(231, 76, 60, 0.12)", color: "#e74c3c", fontSize: 13 }}>
                Retry Attempts: {m.retryCount || 0} {m.lastFailureReason ? `• ${m.lastFailureReason}` : ""}
              </div>
            )}

            <div style={{ display: "flex", gap: 10, marginTop: 14, flexWrap: "wrap" }}>
              {m.status === "PENDING_AUTH" && m.shortUrl && (
                <a href={m.shortUrl} target="_blank" rel="noopener noreferrer" className="btn-gold">
                  Authorize Mandate in UPI App
                </a>
              )}
              {m.status === "ACTIVE" && (
                <button className="btn-outline" onClick={() => onMandateAction(m, "PAUSED")}>
                  Pause Mandate
                </button>
              )}
              {m.status === "PAUSED" && (
                <button className="btn-gold" onClick={() => onMandateAction(m, "ACTIVE")}>
                  Resume Mandate
                </button>
              )}
              {["ACTIVE", "PENDING_AUTH", "PAUSED", "RETRYING"].includes(m.status) && (
                <button className="btn-danger" onClick={() => onMandateAction(m, "REVOKED")}>
                  Revoke Mandate
                </button>
              )}
            </div>
          </div>
        ))
      )}
    </div>
  );
}

export function PaymentHistoryPage({
  payments,
  paymentOrders,
  user,
  onNotify,
}: {
  payments: PaymentRecord[];
  paymentOrders: PaymentOrder[];
  user: User;
  onNotify: (msg: string) => void;
}) {
  const [inspectOrder, setInspectOrder] = useState<PaymentOrder | null>(null);
  const [utr, setUtr] = useState("");

  async function handleOrderVerify(e: React.FormEvent) {
    e.preventDefault();
    if (!inspectOrder) return;
    try {
      if (isLivePaymentConfigured) {
        const token = await user.getIdToken();
        const resp = await fetch(`${FUNCTIONS_BASE_URL}/v1/orders/verify`, {
          method: "POST",
          headers: { "Content-Type": "application/json", Authorization: `Bearer ${token}` },
          body: JSON.stringify({ orderId: inspectOrder.id }),
        });
        const data = await resp.json();
        if (!resp.ok) throw new Error(data.error || "Not yet captured");
        onNotify(`Payment verified! Invoice ${data.invoiceNumber} ready.`);
      } else {
        await updateDoc(doc(db, "payment_orders", inspectOrder.id), {
          utrReference: utr.trim().toUpperCase(),
          status: "VERIFICATION_PENDING",
          updatedAt: serverTimestamp(),
        });
        onNotify("UTR submitted for verification.");
      }
      setInspectOrder(null);
      setUtr("");
    } catch (err) {
      onNotify(err instanceof Error ? err.message : "Failed to verify order");
    }
  }

  return (
    <div style={{ padding: "36px 0", display: "grid", gap: 24 }}>
      <h1 className="font-display" style={{ color: "#f3d579", margin: 0 }}>Payment History & QR Orders</h1>

      {paymentOrders.length > 0 && (
        <div className="glass-card table-wrap">
          <h3 className="font-display" style={{ color: "#d4af37", marginTop: 0 }}>Dynamic UPI QR Orders</h3>
          <table>
            <thead>
              <tr>
                <th>Order Ref</th>
                <th>Plan</th>
                <th>Merchant VPA</th>
                <th>Amount</th>
                <th>UTR / Ref</th>
                <th>Status</th>
                <th>Action</th>
              </tr>
            </thead>
            <tbody>
              {paymentOrders.map((o) => (
                <tr key={o.id}>
                  <td className="font-mono">{o.orderRef}</td>
                  <td>{o.planName} ({o.billingCycle})</td>
                  <td className="font-mono">{o.merchantUpiId}</td>
                  <td>{formatInr(o.amountInr)}</td>
                  <td className="font-mono">{o.utrReference || o.razorpayPaymentId || "-"}</td>
                  <td>
                    <span className={`badge ${o.status === "PAID" ? "active" : o.status === "FAILED" ? "danger" : "pending"}`}>
                      {o.status}
                    </span>
                  </td>
                  <td>
                    {["QR_GENERATED", "VERIFICATION_PENDING"].includes(o.status) && (
                      <button
                        className="btn-outline"
                        onClick={() => {
                          setUtr(o.utrReference || "");
                          setInspectOrder(o);
                        }}
                      >
                        Open QR
                      </button>
                    )}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}

      {inspectOrder && (
        <div style={{ maxWidth: 500, display: "grid", gap: 12 }}>
          <UpiQrCard
            upiUri={inspectOrder.upiUri}
            orderRef={inspectOrder.orderRef}
            amountInr={inspectOrder.amountInr}
            merchantUpiId={inspectOrder.merchantUpiId}
          />
          {inspectOrder.status === "QR_GENERATED" && (
            <form onSubmit={handleOrderVerify} className="glass-card" style={{ display: "grid", gap: 10 }}>
              {!isLivePaymentConfigured && (
                <input
                  className="input"
                  value={utr}
                  onChange={(e) => setUtr(e.target.value)}
                  placeholder="Enter 12-digit UPI UTR"
                  required
                />
              )}
              <div style={{ display: "flex", gap: 8 }}>
                <button type="submit" className="btn-gold">
                  {isLivePaymentConfigured ? "Verify Gateway Capture" : "Submit UTR"}
                </button>
                <button type="button" className="btn-outline" onClick={() => setInspectOrder(null)}>
                  Close
                </button>
              </div>
            </form>
          )}
        </div>
      )}

      <div className="glass-card table-wrap">
        <h3 className="font-display" style={{ color: "#d4af37", marginTop: 0 }}>Verified Payment Ledger</h3>
        <table>
          <thead>
            <tr>
              <th>Date</th>
              <th>Plan</th>
              <th>Method</th>
              <th>Gateway Ref</th>
              <th>Amount</th>
              <th>Status</th>
            </tr>
          </thead>
          <tbody>
            {payments.map((p) => (
              <tr key={p.id}>
                <td>{formatDate(p.paidAt || p.createdAt)}</td>
                <td>{p.planName}</td>
                <td>{p.paymentMethod} {p.upiApp ? `(${p.upiApp})` : ""}</td>
                <td className="font-mono">{p.razorpayPaymentId || "-"}</td>
                <td>{formatInr(p.amountInr)}</td>
                <td><span className={`badge ${p.status === "CAPTURED" ? "active" : "danger"}`}>{p.status}</span></td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </div>
  );
}

export function InvoicesPage({ invoices }: { invoices: Invoice[] }) {
  const [selected, setSelected] = useState<Invoice | null>(null);

  return (
    <div style={{ padding: "36px 0", display: "grid", gap: 20 }}>
      <h1 className="font-display" style={{ color: "#f3d579", margin: 0 }}>Digital Payment Receipts & GST Invoices</h1>
      {invoices.length === 0 ? (
        <div className="glass-card"><p>No verified digital payment receipts generated yet.</p></div>
      ) : (
        <div className="grid-2">
          {invoices.map((inv) => (
            <div key={inv.id} className="glass-card">
              <div style={{ display: "flex", justifyContent: "space-between", alignItems: "center" }}>
                <span className="font-mono" style={{ color: "#d4af37" }}>{inv.invoiceNumber}</span>
                <span className={`badge ${inv.status === "PAID" ? "active" : "danger"}`}>{inv.status}</span>
              </div>
              <h3 style={{ marginBottom: 6 }}>{inv.planName} ({inv.billingCycle})</h3>
              <p style={{ color: "#b8b0a2", fontSize: 13, margin: "4px 0" }}>
                Method: {(inv.paymentMethod || "UPI").replace(/_/g, " ")} {inv.orderRef ? `• Order ${inv.orderRef}` : ""}
              </p>
              <p style={{ color: "#b8b0a2", fontSize: 13, margin: "4px 0 14px" }}>
                Subtotal: {formatInr(inv.subtotalInr)} • GST (18%): {formatInr(inv.taxInr)} • Total: <strong>{formatInr(inv.totalInr)}</strong>
              </p>
              <div style={{ display: "flex", gap: 10 }}>
                <button className="btn-gold" onClick={() => setSelected(inv)}>View Receipt</button>
                <button className="btn-outline" onClick={() => window.print()}>Print / Save PDF</button>
              </div>
            </div>
          ))}
        </div>
      )}

      {selected && (
        <div className="glass-card featured" style={{ maxWidth: 580 }}>
          <div style={{ display: "flex", justifyContent: "space-between", alignItems: "center" }}>
            <span className="badge active">VERIFIED DIGITAL PAYMENT RECEIPT</span>
            <button className="btn-outline" onClick={() => setSelected(null)}>Close</button>
          </div>
          <h2 className="font-display" style={{ color: "#f3d579", margin: "12px 0 4px" }}>
            {selected.invoiceNumber}
          </h2>
          <p style={{ color: "#b8b0a2", marginTop: 0 }}>PRIME CLUB PRIVILEGE SERVICES</p>
          <div style={{ display: "grid", gap: 8, borderTop: "1px solid #28241c", borderBottom: "1px solid #28241c", padding: "12px 0" }}>
            <ReceiptRow label="Member" value={`${selected.customerName} (${selected.customerEmail})`} />
            <ReceiptRow label="Plan" value={`${selected.planName} (${selected.billingCycle})`} />
            <ReceiptRow label="Payment Method" value={(selected.paymentMethod || "UPI").replace(/_/g, " ")} />
            {selected.orderRef && <ReceiptRow label="Order Reference" value={selected.orderRef} />}
            <ReceiptRow label="Gateway / UTR Ref" value={selected.paymentReference || selected.paymentId} />
            <ReceiptRow label="Issued Date" value={formatDate(selected.issuedAt)} />
            <ReceiptRow label="Taxable Subtotal" value={formatInr(selected.subtotalInr)} />
            <ReceiptRow label="GST (18%)" value={formatInr(selected.taxInr)} />
            <ReceiptRow label="Total Paid" value={formatInr(selected.totalInr)} />
          </div>
          <div style={{ marginTop: 14 }}>
            <button className="btn-gold" onClick={() => window.print()}>Print / Download PDF Receipt</button>
          </div>
        </div>
      )}
    </div>
  );
}

function ReceiptRow({ label, value }: { label: string; value: string }) {
  return (
    <div style={{ display: "flex", justifyContent: "space-between", gap: 12, fontSize: 14 }}>
      <span style={{ color: "#b8b0a2" }}>{label}</span>
      <span className="font-mono" style={{ color: "#f4efe6", textAlign: "right" }}>{value}</span>
    </div>
  );
}

export function ProfilePage({
  profile,
  user,
  onNotify,
}: {
  profile: UserProfile | null;
  user: User;
  onNotify: (msg: string) => void;
}) {
  const [fullName, setFullName] = useState(profile?.fullName || user.displayName || "");
  const [phone, setPhone] = useState(profile?.phone || "");
  const [city, setCity] = useState(profile?.city || "");

  useEffect(() => {
    setFullName(profile?.fullName || user.displayName || "");
    setPhone(profile?.phone || "");
    setCity(profile?.city || "");
  }, [profile, user]);

  async function save(e: React.FormEvent) {
    e.preventDefault();
    await updateDoc(doc(db, "users", user.uid), {
      fullName: fullName.trim(),
      phone: phone.trim(),
      city: city.trim(),
      updatedAt: serverTimestamp(),
    });
    onNotify("Profile saved.");
  }

  return (
    <div style={{ padding: "36px 0", maxWidth: 560 }}>
      <h1 className="font-display" style={{ color: "#f3d579" }}>Member Profile</h1>
      <form onSubmit={save} className="glass-card" style={{ display: "grid", gap: 14 }}>
        <input className="input" value={fullName} onChange={(e) => setFullName(e.target.value)} placeholder="Full Name" required />
        <input className="input" value={phone} onChange={(e) => setPhone(e.target.value)} placeholder="Phone (+91 ...)" />
        <input className="input" value={city} onChange={(e) => setCity(e.target.value)} placeholder="City" />
        <button type="submit" className="btn-gold">Save Changes</button>
      </form>
    </div>
  );
}

export function ContactPage({
  user,
  settings,
  onNotify,
}: {
  user: User | null;
  settings: PlatformSetting;
  onNotify: (msg: string) => void;
}) {
  const [name, setName] = useState(user?.displayName || "");
  const [email, setEmail] = useState(user?.email || "");
  const [subject, setSubject] = useState("");
  const [message, setMessage] = useState("");

  async function submit(e: React.FormEvent) {
    e.preventDefault();
    if (!user) {
      onNotify("Please sign in first to submit a concierge ticket.");
      return;
    }
    await addDoc(collection(db, "contact_inquiries"), {
      userId: user.uid,
      name: name.trim(),
      email: email.trim(),
      subject: subject.trim(),
      message: message.trim(),
      status: "NEW",
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    });
    setSubject("");
    setMessage("");
    onNotify("Concierge inquiry submitted.");
  }

  return (
    <div style={{ padding: "36px 0", maxWidth: 640 }}>
      <h1 className="font-display" style={{ color: "#f3d579" }}>Contact Concierge</h1>
      <p style={{ color: "#b8b0a2" }}>{settings.supportEmail} • {settings.conciergePhone}</p>
      <form onSubmit={submit} className="glass-card" style={{ display: "grid", gap: 12 }}>
        <input className="input" value={name} onChange={(e) => setName(e.target.value)} placeholder="Name" required />
        <input className="input" value={email} onChange={(e) => setEmail(e.target.value)} placeholder="Email" required />
        <input className="input" value={subject} onChange={(e) => setSubject(e.target.value)} placeholder="Subject" required />
        <textarea className="input" rows={4} value={message} onChange={(e) => setMessage(e.target.value)} placeholder="How may our concierge assist you?" required />
        <button type="submit" className="btn-gold">Submit Inquiry</button>
      </form>
    </div>
  );
}

export function LegalPage({ type }: { type: "terms" | "privacy" }) {
  return (
    <div style={{ padding: "36px 0", maxWidth: 820 }}>
      <div className="glass-card">
        <h1 className="font-display" style={{ color: "#f3d579" }}>
          {type === "terms" ? "Terms & Conditions" : "Privacy Policy"}
        </h1>
        <p style={{ color: "#b8b0a2", lineHeight: 1.8 }}>
          {type === "terms"
            ? "PRIME CLUB supports one-time Dynamic UPI QR membership orders and recurring UPI AutoPay mandates. Paid tiers activate solely upon verified payment confirmation from our backend gateway. One-time UPI QR payments do not enable AutoPay; recurring billing requires authorizing an explicit UPI AutoPay mandate."
            : "PRIME CLUB isolates customer PII, UPI handles, payment orders, subscriptions, and digital receipts per authenticated Firebase user ID using zero-trust Firestore Security Rules. Gateway secrets are encrypted on the backend and never exposed to client browsers or mobile apps."}
        </p>
      </div>
    </div>
  );
}
