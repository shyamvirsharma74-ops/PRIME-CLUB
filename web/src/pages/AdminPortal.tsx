import React, { useEffect, useState } from "react";
import { User } from "firebase/auth";
import {
  addDoc,
  collection,
  doc,
  onSnapshot,
  runTransaction,
  serverTimestamp,
  setDoc,
  Timestamp,
  updateDoc,
} from "firebase/firestore";
import { db, FUNCTIONS_BASE_URL, isLivePaymentConfigured } from "../firebase";
import {
  AdminGatewayConfig,
  buildUpiUri,
  formatDate,
  formatInr,
  MembershipPlan,
  PaymentMandate,
  PaymentOrder,
  PaymentRecord,
  PlatformSetting,
  Subscription,
  UserProfile,
} from "../types";
import { UpiQrCard } from "../components/UpiQrCard";

export function AdminPortalPage({
  isAdmin,
  adminUser,
  plans,
  settings,
  onNotify,
}: {
  isAdmin: boolean;
  adminUser: User | null;
  plans: MembershipPlan[];
  settings: PlatformSetting;
  onNotify: (msg: string) => void;
}) {
  const [tab, setTab] = useState<"overview" | "plans" | "upi" | "customers" | "ledger" | "settings">(
    "overview"
  );
  const [users, setUsers] = useState<UserProfile[]>([]);
  const [subs, setSubs] = useState<Subscription[]>([]);
  const [paymentOrders, setPaymentOrders] = useState<PaymentOrder[]>([]);
  const [payments, setPayments] = useState<PaymentRecord[]>([]);
  const [mandates, setMandates] = useState<PaymentMandate[]>([]);
  const [gatewayConfig, setGatewayConfig] = useState<AdminGatewayConfig | null>(null);

  const [brandTagline, setBrandTagline] = useState(settings.tagline);
  const [supportEmail, setSupportEmail] = useState(settings.supportEmail);
  const [conciergePhone, setConciergePhone] = useState(settings.conciergePhone || "+91 22 6900 9999");

  // Merchant UPI & Gateway Settings
  const [merchantUpiId, setMerchantUpiId] = useState(settings.merchantUpiId || "primeclub@okaxis");
  const [merchantDisplayName, setMerchantDisplayName] = useState(
    settings.merchantDisplayName || settings.brandName || "PRIME CLUB"
  );
  const [qrEnabled, setQrEnabled] = useState(settings.qrPaymentsEnabled !== false);
  const [autoPayEnabled, setAutoPayEnabled] = useState(settings.upiAutoPayEnabled !== false);
  const [paymentMode, setPaymentMode] = useState<"TEST_SANDBOX" | "LIVE">(settings.paymentMode || "TEST_SANDBOX");
  const [gatewayKeyId, setGatewayKeyId] = useState(settings.razorpayPublicKeyId || "");
  const [gatewayKeySecret, setGatewayKeySecret] = useState("");
  const [gatewayWebhookSecret, setGatewayWebhookSecret] = useState("");
  const [previewPlanId, setPreviewPlanId] = useState("");

  const [editingPlanId, setEditingPlanId] = useState<string | null>(null);
  const [planCode, setPlanCode] = useState<"SILVER" | "GOLD" | "BLACK">("GOLD");
  const [planName, setPlanName] = useState("");
  const [planTagline, setPlanTagline] = useState("Luxury concierge and priority hospitality");
  const [planCycle, setPlanCycle] = useState<"MONTHLY" | "YEARLY">("MONTHLY");
  const [planPrice, setPlanPrice] = useState("2999");
  const [planRazorpayId, setPlanRazorpayId] = useState("");

  const [notifUserId, setNotifUserId] = useState("");
  const [notifTitle, setNotifTitle] = useState("");
  const [notifBody, setNotifBody] = useState("");
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    setBrandTagline(settings.tagline);
    setSupportEmail(settings.supportEmail);
    setConciergePhone(settings.conciergePhone || "+91 22 6900 9999");
    setMerchantUpiId(gatewayConfig?.merchantUpiId || settings.merchantUpiId || "primeclub@okaxis");
    setMerchantDisplayName(
      gatewayConfig?.merchantDisplayName || settings.merchantDisplayName || settings.brandName || "PRIME CLUB"
    );
    setQrEnabled(settings.qrPaymentsEnabled !== false);
    setAutoPayEnabled(settings.upiAutoPayEnabled !== false);
    setPaymentMode((gatewayConfig?.mode || settings.paymentMode || "TEST_SANDBOX") as "TEST_SANDBOX" | "LIVE");
    setGatewayKeyId(gatewayConfig?.keyId || settings.razorpayPublicKeyId || "");
  }, [settings, gatewayConfig]);

  useEffect(() => {
    if (plans.length > 0 && !previewPlanId) {
      setPreviewPlanId(plans[0].id);
    }
  }, [plans, previewPlanId]);

  useEffect(() => {
    if (!isAdmin) return;
    const u1 = onSnapshot(collection(db, "users"), (s) => {
      const list = s.docs.map((d) => ({ id: d.id, ...(d.data() as Omit<UserProfile, "id">) }));
      setUsers(list);
      if (list.length > 0 && !notifUserId) {
        setNotifUserId(list[0].userId);
      }
    });
    const u2 = onSnapshot(collection(db, "subscriptions"), (s) =>
      setSubs(s.docs.map((d) => ({ id: d.id, ...(d.data() as Omit<Subscription, "id">) })))
    );
    const u3 = onSnapshot(collection(db, "payments"), (s) =>
      setPayments(s.docs.map((d) => ({ id: d.id, ...(d.data() as Omit<PaymentRecord, "id">) })))
    );
    const u4 = onSnapshot(collection(db, "payment_mandates"), (s) =>
      setMandates(s.docs.map((d) => ({ id: d.id, ...(d.data() as Omit<PaymentMandate, "id">) })))
    );
    const u5 = onSnapshot(collection(db, "payment_orders"), (s) =>
      setPaymentOrders(s.docs.map((d) => ({ id: d.id, ...(d.data() as Omit<PaymentOrder, "id">) })))
    );
    const u6 = onSnapshot(doc(db, "admin_payment_config", "gateway"), (s) => {
      if (s.exists()) setGatewayConfig(s.data() as AdminGatewayConfig);
    });
    return () => {
      u1();
      u2();
      u3();
      u4();
      u5();
      u6();
    };
  }, [isAdmin, notifUserId]);

  if (!isAdmin) {
    return (
      <div style={{ padding: "48px 0" }}>
        <div className="glass-card">
          <h2 style={{ color: "#e74c3c" }}>Admin Access Denied</h2>
          <p style={{ color: "#b8b0a2" }}>
            Only verified PRIME CLUB administrators may view this panel.
          </p>
        </div>
      </div>
    );
  }

  const activeCount = subs.filter((s) => s.status === "ACTIVE").length;
  const expiredCount = subs.filter((s) => ["EXPIRED", "CANCELLED"].includes(s.status)).length;
  const pendingSubs = subs.filter((s) => s.status === "PENDING");
  const pendingQrOrders = paymentOrders.filter((o) =>
    ["QR_GENERATED", "VERIFICATION_PENDING"].includes(o.status)
  );
  const mrr = subs
    .filter((s) => s.status === "ACTIVE" && s.billingCycle === "MONTHLY")
    .reduce((a, b) => a + b.amountInr, 0);
  const arr = subs
    .filter((s) => s.status === "ACTIVE" && s.billingCycle === "YEARLY")
    .reduce((a, b) => a + b.amountInr, 0);
  const refundedPayments = payments.filter((p) => p.status === "REFUNDED");

  const previewPlan = plans.find((p) => p.id === previewPlanId) || plans[0];

  async function savePlan(e: React.FormEvent) {
    e.preventDefault();
    const ref = editingPlanId
      ? doc(db, "membership_plans", editingPlanId)
      : doc(collection(db, "membership_plans"));
    const payload = {
      code: planCode,
      name: planName.trim(),
      tagline: planTagline.trim() || "Luxury concierge and priority hospitality",
      billingCycle: planCycle,
      priceInr: Number(planPrice) || 2999,
      currency: "INR",
      razorpayPlanId: planRazorpayId.trim(),
      features: ["Priority Lounge Access", "24/7 Concierge"],
      active: true,
      featured: false,
      sortOrder: plans.length + 1,
      updatedAt: serverTimestamp(),
    };
    if (editingPlanId) {
      await updateDoc(ref, payload);
      onNotify("Membership plan updated.");
    } else {
      await setDoc(ref, { ...payload, createdAt: serverTimestamp() });
      onNotify("Membership plan created.");
    }
    setEditingPlanId(null);
    setPlanName("");
    setPlanRazorpayId("");
  }

  async function saveGatewayAndUpiSettings(e: React.FormEvent) {
    e.preventDefault();
    if (!merchantUpiId.includes("@")) {
      onNotify("Enter a valid Merchant UPI ID (e.g. primeclub@okaxis).");
      return;
    }
    setBusy(true);
    try {
      if (isLivePaymentConfigured && adminUser) {
        const token = await adminUser.getIdToken();
        const resp = await fetch(`${FUNCTIONS_BASE_URL}/v1/admin/gateway-config`, {
          method: "POST",
          headers: { "Content-Type": "application/json", Authorization: `Bearer ${token}` },
          body: JSON.stringify({
            merchantUpiId: merchantUpiId.trim().toLowerCase(),
            merchantDisplayName: merchantDisplayName.trim() || "PRIME CLUB",
            qrPaymentsEnabled: qrEnabled,
            upiAutoPayEnabled: autoPayEnabled,
            mode: paymentMode,
            keyId: gatewayKeyId.trim(),
            keySecret: gatewayKeySecret.trim(),
            webhookSecret: gatewayWebhookSecret.trim(),
          }),
        });
        const data = await resp.json();
        if (!resp.ok) throw new Error(data.error || "Failed to save gateway config");
        onNotify("Merchant UPI & encrypted gateway credentials saved.");
      } else {
        await setDoc(
          doc(db, "settings", "public"),
          {
            ...settings,
            merchantUpiId: merchantUpiId.trim().toLowerCase(),
            merchantDisplayName: merchantDisplayName.trim() || "PRIME CLUB",
            qrPaymentsEnabled: qrEnabled,
            upiAutoPayEnabled: autoPayEnabled,
            paymentMode,
            razorpayPublicKeyId: gatewayKeyId.trim(),
            updatedAt: serverTimestamp(),
          },
          { merge: true }
        );
        const masked =
          gatewayKeySecret.trim().length > 4
            ? `${gatewayKeySecret.trim().slice(0, 4)}****${gatewayKeySecret.trim().slice(-2)}`
            : gatewayConfig?.keySecretMasked || "";
        await setDoc(
          doc(db, "admin_payment_config", "gateway"),
          {
            provider: "RAZORPAY",
            keyId: gatewayKeyId.trim(),
            keySecretMasked: masked,
            hasKeySecret: Boolean(gatewayKeySecret.trim() || gatewayConfig?.hasKeySecret),
            hasWebhookSecret: Boolean(gatewayWebhookSecret.trim() || gatewayConfig?.hasWebhookSecret),
            merchantUpiId: merchantUpiId.trim().toLowerCase(),
            merchantDisplayName: merchantDisplayName.trim() || "PRIME CLUB",
            qrPaymentsEnabled: qrEnabled,
            upiAutoPayEnabled: autoPayEnabled,
            mode: paymentMode,
            updatedBy: adminUser?.uid || "",
            updatedAt: serverTimestamp(),
          },
          { merge: true }
        );
        onNotify(
          gatewayKeySecret.trim() || gatewayWebhookSecret.trim()
            ? "UPI settings saved. Note: Deploy Cloud Functions + CONFIG_ENCRYPTION_KEY to encrypt & persist raw secrets server-side."
            : "Merchant UPI & QR settings saved."
        );
      }
      setGatewayKeySecret("");
      setGatewayWebhookSecret("");
    } catch (err) {
      onNotify(err instanceof Error ? err.message : "Failed to save payment settings");
    } finally {
      setBusy(false);
    }
  }

  async function verifyAndActivateQrOrder(order: PaymentOrder) {
    setBusy(true);
    try {
      await runTransaction(db, async (tx) => {
        const orderRef = doc(db, "payment_orders", order.id);
        const snap = await tx.get(orderRef);
        if (!snap.exists()) throw new Error("QR order not found");
        if (snap.data()?.status === "PAID") {
          throw new Error("Order already processed (duplicate prevented)");
        }

        const nextDate = new Date();
        if (order.billingCycle === "YEARLY") nextDate.setFullYear(nextDate.getFullYear() + 1);
        else nextDate.setMonth(nextDate.getMonth() + 1);
        const nextTs = Timestamp.fromDate(nextDate);

        const subId = `SUB-QR-${order.id}`;
        const payId = `PAY-QR-${order.id}`;
        const invId = `INV-QR-${order.id}`;
        const invNo = `PC-${new Date().getFullYear()}-${invId.slice(-6).toUpperCase()}`;
        const subtotalInr = order.subtotalInr || Math.round((order.amountInr * 100) / 118);
        const taxInr = order.taxInr || order.amountInr - subtotalInr;
        const utrOrRef = order.utrReference || `SBXQR-${order.orderRef}`;

        tx.update(orderRef, {
          status: "PAID",
          subscriptionId: subId,
          invoiceId: invId,
          razorpayPaymentId: utrOrRef,
          paidAt: serverTimestamp(),
          updatedAt: serverTimestamp(),
        });

        tx.set(doc(db, "subscriptions", subId), {
          userId: order.userId,
          userEmail: order.userEmail,
          userName: order.userName,
          planId: order.planId,
          planCode: order.planCode,
          planName: order.planName,
          billingCycle: order.billingCycle,
          amountInr: order.amountInr,
          status: "ACTIVE",
          autoRenew: false,
          cancelAtPeriodEnd: false,
          startDate: serverTimestamp(),
          currentPeriodEnd: nextTs,
          nextBillingDate: nextTs,
          createdAt: serverTimestamp(),
          updatedAt: serverTimestamp(),
        });

        tx.set(doc(db, "payments", payId), {
          userId: order.userId,
          subscriptionId: subId,
          orderId: order.id,
          invoiceId: invId,
          planName: order.planName,
          amountInr: order.amountInr,
          currency: "INR",
          paymentMethod: "UPI_QR_SANDBOX",
          razorpayPaymentId: utrOrRef,
          status: "CAPTURED",
          paidAt: serverTimestamp(),
          createdAt: serverTimestamp(),
          updatedAt: serverTimestamp(),
        });

        tx.set(doc(db, "invoices", invId), {
          invoiceNumber: invNo,
          userId: order.userId,
          customerName: order.userName,
          customerEmail: order.userEmail,
          subscriptionId: subId,
          paymentId: payId,
          planName: order.planName,
          billingCycle: order.billingCycle,
          paymentMethod: "UPI_QR_SANDBOX",
          paymentReference: utrOrRef,
          orderRef: order.orderRef,
          subtotalInr,
          taxInr,
          totalInr: order.amountInr,
          currency: "INR",
          status: "PAID",
          issuedAt: serverTimestamp(),
          createdAt: serverTimestamp(),
          updatedAt: serverTimestamp(),
        });

        tx.update(doc(db, "users", order.userId), {
          membershipTier: order.planCode,
          membershipStatus: "ACTIVE",
          activePlanId: order.planId,
          activeSubscriptionId: subId,
          updatedAt: serverTimestamp(),
        });
      });

      await addDoc(collection(db, "notifications"), {
        userId: order.userId,
        title: `${order.planName} Activated (UPI QR)`,
        body: `Verified UPI QR payment of ${formatInr(order.amountInr)} (${order.orderRef}). Digital receipt generated.`,
        category: "MEMBERSHIP",
        read: false,
        actionRoute: "invoices",
        createdAt: serverTimestamp(),
        updatedAt: serverTimestamp(),
      });

      onNotify(`QR Order ${order.orderRef} verified & activated!`);
    } catch (err) {
      onNotify(err instanceof Error ? err.message : "Failed to verify QR order");
    } finally {
      setBusy(false);
    }
  }

  async function dispatchRenewalReminders() {
    setBusy(true);
    try {
      if (isLivePaymentConfigured && adminUser) {
        const token = await adminUser.getIdToken();
        const resp = await fetch(`${FUNCTIONS_BASE_URL}/v1/subscriptions/send-renewal-reminders`, {
          method: "POST",
          headers: { "Content-Type": "application/json", Authorization: `Bearer ${token}` },
          body: JSON.stringify({ daysAhead: 7 }),
        });
        const data = await resp.json();
        if (!resp.ok) throw new Error(data.error || "Reminder dispatch failed");
        onNotify(`Dispatched renewal notifications to ${data.notifiedCount} member(s).`);
      } else {
        const autoSubs = subs.filter((s) => s.status === "ACTIVE" && s.autoRenew);
        for (const s of autoSubs) {
          await addDoc(collection(db, "notifications"), {
            userId: s.userId,
            title: `Upcoming AutoPay Renewal — ${s.planName}`,
            body: `Your ${s.billingCycle.toLowerCase()} AutoPay mandate (${formatInr(s.amountInr)}) renews on ${formatDate(s.nextBillingDate || s.currentPeriodEnd)}.`,
            category: "MANDATE",
            read: false,
            actionRoute: "mandates",
            createdAt: serverTimestamp(),
            updatedAt: serverTimestamp(),
          });
        }
        onNotify(`Sent renewal reminders to ${autoSubs.length} AutoPay member(s).`);
      }
    } catch (err) {
      onNotify(err instanceof Error ? err.message : "Failed to dispatch reminders");
    } finally {
      setBusy(false);
    }
  }

  async function approveSandboxSubscription(sub: Subscription) {
    const linkedMandate = mandates.find(
      (m) => m.id === sub.mandateId || m.subscriptionId === sub.id
    );
    const nextDate = new Date();
    if (sub.billingCycle === "YEARLY") nextDate.setFullYear(nextDate.getFullYear() + 1);
    else nextDate.setMonth(nextDate.getMonth() + 1);
    const nextTs = Timestamp.fromDate(nextDate);

    const payRef = doc(collection(db, "payments"));
    const invRef = doc(collection(db, "invoices"));
    const subtotalInr = Math.round((sub.amountInr * 100) / 118);
    const taxInr = sub.amountInr - subtotalInr;
    const invNo = `PC-${new Date().getFullYear()}-${invRef.id.slice(0, 6).toUpperCase()}`;

    await updateDoc(doc(db, "subscriptions", sub.id), {
      status: "ACTIVE",
      autoRenew: true,
      cancelAtPeriodEnd: false,
      startDate: serverTimestamp(),
      currentPeriodEnd: nextTs,
      nextBillingDate: nextTs,
      updatedAt: serverTimestamp(),
    });
    if (linkedMandate) {
      await updateDoc(doc(db, "payment_mandates", linkedMandate.id), {
        status: "ACTIVE",
        lastDebitAt: serverTimestamp(),
        nextDebitAt: nextTs,
        updatedAt: serverTimestamp(),
      });
    }
    await setDoc(payRef, {
      userId: sub.userId,
      subscriptionId: sub.id,
      mandateId: linkedMandate?.id || "",
      invoiceId: invRef.id,
      planName: sub.planName,
      amountInr: sub.amountInr,
      currency: "INR",
      paymentMethod: "UPI_AUTOPAY_SANDBOX",
      upiApp: linkedMandate?.upiApp || "GPAY",
      razorpayPaymentId: `sbx_pay_${payRef.id.slice(0, 10)}`,
      status: "CAPTURED",
      paidAt: serverTimestamp(),
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    });
    await setDoc(invRef, {
      invoiceNumber: invNo,
      userId: sub.userId,
      customerName: sub.userName,
      customerEmail: sub.userEmail,
      subscriptionId: sub.id,
      paymentId: payRef.id,
      planName: sub.planName,
      billingCycle: sub.billingCycle,
      paymentMethod: "UPI_AUTOPAY_SANDBOX",
      paymentReference: `sbx_pay_${payRef.id.slice(0, 10)}`,
      subtotalInr,
      taxInr,
      totalInr: sub.amountInr,
      currency: "INR",
      status: "PAID",
      issuedAt: serverTimestamp(),
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    });
    await updateDoc(doc(db, "users", sub.userId), {
      membershipTier: sub.planCode,
      membershipStatus: "ACTIVE",
      activePlanId: sub.planId,
      activeSubscriptionId: sub.id,
      updatedAt: serverTimestamp(),
    });
    await addDoc(collection(db, "notifications"), {
      userId: sub.userId,
      title: `${sub.planName} Activated`,
      body: `Verified payment of ${formatInr(sub.amountInr)} recorded. Invoice ${invNo} is ready.`,
      category: "MEMBERSHIP",
      read: false,
      actionRoute: "invoices",
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    });
    onNotify(`Subscription ${sub.planName} verified & activated.`);
  }

  async function issueRefund(p: PaymentRecord) {
    if (isLivePaymentConfigured && adminUser) {
      const token = await adminUser.getIdToken();
      const resp = await fetch(`${FUNCTIONS_BASE_URL}/v1/admin/refund`, {
        method: "POST",
        headers: { "Content-Type": "application/json", Authorization: `Bearer ${token}` },
        body: JSON.stringify({
          paymentId: p.id,
          amountInr: p.amountInr,
          reason: "Admin-initiated refund",
        }),
      });
      const data = await resp.json();
      if (!resp.ok) throw new Error(data.error || "Refund failed");
    } else {
      await updateDoc(doc(db, "payments", p.id), {
        status: "REFUNDED",
        refundAmountInr: p.amountInr,
        failureReason: "Admin-initiated sandbox refund",
        updatedAt: serverTimestamp(),
      });
      if (p.invoiceId) {
        await updateDoc(doc(db, "invoices", p.invoiceId), {
          status: "REFUNDED",
          updatedAt: serverTimestamp(),
        });
      }
    }
    onNotify(`Refund issued for ${p.planName}.`);
  }

  async function saveSettings(e: React.FormEvent) {
    e.preventDefault();
    await setDoc(
      doc(db, "settings", "public"),
      {
        ...settings,
        tagline: brandTagline.trim(),
        supportEmail: supportEmail.trim(),
        conciergePhone: conciergePhone.trim(),
        updatedAt: serverTimestamp(),
      },
      { merge: true }
    );
    onNotify("Website settings updated.");
  }

  async function sendNotification(e: React.FormEvent) {
    e.preventDefault();
    if (!notifUserId) return;
    await addDoc(collection(db, "notifications"), {
      userId: notifUserId,
      title: notifTitle.trim(),
      body: notifBody.trim(),
      category: "CONCIERGE",
      read: false,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    });
    setNotifTitle("");
    setNotifBody("");
    onNotify("Notification dispatched to member.");
  }

  return (
    <div style={{ padding: "36px 0", display: "grid", gap: 24 }}>
      <div style={{ display: "flex", justifyContent: "space-between", flexWrap: "wrap", gap: 12, alignItems: "center" }}>
        <div>
          <h1 className="font-display" style={{ color: "#f3d579", margin: 0 }}>PRIME CLUB Admin Panel</h1>
          <p style={{ color: "#b8b0a2", margin: "4px 0 0" }}>
            Signed in as {adminUser?.email} (Verified Administrator)
          </p>
        </div>
        <div style={{ display: "flex", gap: 8, flexWrap: "wrap" }}>
          {(
            [
              ["overview", "OVERVIEW"],
              ["plans", "PLANS"],
              ["upi", "UPI & QR"],
              ["customers", "CUSTOMERS"],
              ["ledger", "LEDGER"],
              ["settings", "SETTINGS"],
            ] as const
          ).map(([key, label]) => (
            <button
              key={key}
              className={tab === key ? "btn-gold" : "btn-outline"}
              onClick={() => setTab(key)}
            >
              {label}
            </button>
          ))}
        </div>
      </div>

      {tab === "overview" && (
        <>
          <div className="grid-3">
            <div className="glass-card"><div style={{ fontSize: 12, color: "#b8b0a2" }}>TOTAL CUSTOMERS</div><h2>{users.length}</h2></div>
            <div className="glass-card"><div style={{ fontSize: 12, color: "#b8b0a2" }}>ACTIVE MEMBERSHIPS</div><h2>{activeCount}</h2></div>
            <div className="glass-card"><div style={{ fontSize: 12, color: "#b8b0a2" }}>EXPIRED / CANCELLED</div><h2>{expiredCount}</h2></div>
            <div className="glass-card"><div style={{ fontSize: 12, color: "#b8b0a2" }}>MONTHLY REVENUE</div><h2>{formatInr(mrr)}</h2></div>
            <div className="glass-card"><div style={{ fontSize: 12, color: "#b8b0a2" }}>YEARLY REVENUE</div><h2>{formatInr(arr)}</h2></div>
            <div className="glass-card"><div style={{ fontSize: 12, color: "#b8b0a2" }}>PENDING QR ORDERS</div><h2>{pendingQrOrders.length}</h2></div>
          </div>

          <div style={{ display: "flex", gap: 12, flexWrap: "wrap" }}>
            <button className="btn-outline" disabled={busy} onClick={dispatchRenewalReminders}>
              Dispatch AutoPay Renewal Reminders
            </button>
            <span className="badge">REFUNDED RECORDS: {refundedPayments.length}</span>
          </div>

          <div className="glass-card">
            <h3 className="font-display" style={{ color: "#d4af37", marginTop: 0 }}>
              Pending UPI QR Order Verifications ({pendingQrOrders.length})
            </h3>
            {pendingQrOrders.length === 0 ? (
              <p style={{ color: "#b8b0a2" }}>No pending UPI QR orders awaiting verification.</p>
            ) : (
              <div style={{ display: "grid", gap: 12 }}>
                {pendingQrOrders.map((o) => (
                  <div key={o.id} style={{ display: "flex", justifyContent: "space-between", alignItems: "center", gap: 12, flexWrap: "wrap", borderBottom: "1px solid #28241c", paddingBottom: 12 }}>
                    <div>
                      <span className="font-mono" style={{ color: "#d4af37" }}>{o.orderRef}</span>{" "}
                      <strong>{o.userName}</strong> ({o.userEmail}) — {o.planName} ({formatInr(o.amountInr)})
                      {o.utrReference && (
                        <div className="font-mono" style={{ fontSize: 12, color: "#2ecc71" }}>
                          Customer UTR: {o.utrReference}
                        </div>
                      )}
                    </div>
                    <button className="btn-gold" disabled={busy} onClick={() => verifyAndActivateQrOrder(o)}>
                      Verify QR Payment & Activate
                    </button>
                  </div>
                ))}
              </div>
            )}
          </div>

          <div className="glass-card">
            <h3 className="font-display" style={{ color: "#d4af37", marginTop: 0 }}>
              Pending Mandate Authorizations ({pendingSubs.length})
            </h3>
            {pendingSubs.length === 0 ? (
              <p style={{ color: "#b8b0a2" }}>No pending subscriptions awaiting verification.</p>
            ) : (
              <div style={{ display: "grid", gap: 12 }}>
                {pendingSubs.map((s) => (
                  <div key={s.id} style={{ display: "flex", justifyContent: "space-between", alignItems: "center", gap: 12, flexWrap: "wrap", borderBottom: "1px solid #28241c", paddingBottom: 12 }}>
                    <div>
                      <strong>{s.userName}</strong> ({s.userEmail}) — {s.planName} ({formatInr(s.amountInr)})
                    </div>
                    <button className="btn-gold" disabled={busy} onClick={() => approveSandboxSubscription(s)}>
                      Verify AutoPay & Activate
                    </button>
                  </div>
                ))}
              </div>
            )}
          </div>
        </>
      )}

      {tab === "plans" && (
        <>
          <form onSubmit={savePlan} className="glass-card" style={{ display: "grid", gap: 12, maxWidth: 640 }}>
            <h3 className="font-display" style={{ color: "#d4af37", margin: 0 }}>
              {editingPlanId ? "Edit Membership Plan" : "Create Membership Plan"}
            </h3>
            <div className="grid-2">
              <select className="input" value={planCode} onChange={(e) => setPlanCode(e.target.value as "SILVER" | "GOLD" | "BLACK")}>
                <option value="SILVER">SILVER</option>
                <option value="GOLD">GOLD</option>
                <option value="BLACK">BLACK</option>
              </select>
              <select className="input" value={planCycle} onChange={(e) => setPlanCycle(e.target.value as "MONTHLY" | "YEARLY")}>
                <option value="MONTHLY">MONTHLY</option>
                <option value="YEARLY">YEARLY</option>
              </select>
            </div>
            <input className="input" value={planName} onChange={(e) => setPlanName(e.target.value)} placeholder="Plan Name" required />
            <input className="input" value={planTagline} onChange={(e) => setPlanTagline(e.target.value)} placeholder="Plan Tagline" required />
            <input className="input" value={planPrice} onChange={(e) => setPlanPrice(e.target.value)} placeholder="Price (INR)" required />
            <input className="input" value={planRazorpayId} onChange={(e) => setPlanRazorpayId(e.target.value)} placeholder="Razorpay Plan ID (optional for live mode)" />
            <div style={{ display: "flex", gap: 10 }}>
              <button className="btn-gold" type="submit">{editingPlanId ? "Save Plan" : "Create Plan"}</button>
              {editingPlanId && (
                <button type="button" className="btn-outline" onClick={() => { setEditingPlanId(null); setPlanName(""); }}>
                  Cancel Edit
                </button>
              )}
            </div>
          </form>

          <div className="glass-card table-wrap">
            <h3 className="font-display" style={{ color: "#d4af37", marginTop: 0 }}>Membership Plans</h3>
            <table>
              <thead><tr><th>Name</th><th>Tier</th><th>Cycle</th><th>Price</th><th>Status</th><th>Actions</th></tr></thead>
              <tbody>
                {plans.map((p) => (
                  <tr key={p.id}>
                    <td>{p.name}</td>
                    <td>{p.code}</td>
                    <td>{p.billingCycle}</td>
                    <td>{formatInr(p.priceInr)}</td>
                    <td><span className={`badge ${p.active ? "active" : "danger"}`}>{p.active ? "ACTIVE" : "INACTIVE"}</span></td>
                    <td style={{ display: "flex", gap: 8 }}>
                      <button
                        className="btn-outline"
                        onClick={() => {
                          setEditingPlanId(p.id);
                          setPlanCode(p.code);
                          setPlanName(p.name);
                          setPlanTagline(p.tagline);
                          setPlanCycle(p.billingCycle);
                          setPlanPrice(String(p.priceInr));
                          setPlanRazorpayId(p.razorpayPlanId || "");
                        }}
                      >
                        Edit
                      </button>
                      <button
                        className="btn-outline"
                        onClick={() => updateDoc(doc(db, "membership_plans", p.id), { active: !p.active, updatedAt: serverTimestamp() })}
                      >
                        {p.active ? "Deactivate" : "Activate"}
                      </button>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </>
      )}

      {tab === "upi" && (
        <div className="grid-2" style={{ alignItems: "start" }}>
          <form onSubmit={saveGatewayAndUpiSettings} className="glass-card" style={{ display: "grid", gap: 12 }}>
            <h3 className="font-display" style={{ color: "#d4af37", margin: 0 }}>
              Merchant UPI & Payment Gateway Credentials
            </h3>
            <p style={{ color: "#b8b0a2", fontSize: 13, margin: 0 }}>
              Secret keys are encrypted server-side via Cloud Functions and never exposed to client frontends.
            </p>
            <label style={{ fontSize: 13, color: "#b8b0a2" }}>
              Merchant UPI ID (VPA)
              <input
                className="input"
                value={merchantUpiId}
                onChange={(e) => setMerchantUpiId(e.target.value)}
                placeholder="primeclub@okaxis"
                required
                style={{ marginTop: 6 }}
              />
            </label>
            <label style={{ fontSize: 13, color: "#b8b0a2" }}>
              Merchant Display Name
              <input
                className="input"
                value={merchantDisplayName}
                onChange={(e) => setMerchantDisplayName(e.target.value)}
                placeholder="PRIME CLUB"
                required
                style={{ marginTop: 6 }}
              />
            </label>

            <label style={{ display: "flex", alignItems: "center", gap: 10, fontSize: 14 }}>
              <input type="checkbox" checked={qrEnabled} onChange={(e) => setQrEnabled(e.target.checked)} />
              Enable Dynamic UPI QR Payments
            </label>
            <label style={{ display: "flex", alignItems: "center", gap: 10, fontSize: 14 }}>
              <input type="checkbox" checked={autoPayEnabled} onChange={(e) => setAutoPayEnabled(e.target.checked)} />
              Enable Recurring UPI AutoPay Mandates
            </label>

            <label style={{ fontSize: 13, color: "#b8b0a2" }}>
              Payment Mode
              <select
                className="input"
                value={paymentMode}
                onChange={(e) => setPaymentMode(e.target.value as "TEST_SANDBOX" | "LIVE")}
                style={{ marginTop: 6 }}
              >
                <option value="TEST_SANDBOX">TEST_SANDBOX</option>
                <option value="LIVE">LIVE</option>
              </select>
            </label>

            <label style={{ fontSize: 13, color: "#b8b0a2" }}>
              Razorpay Public Key ID
              <input
                className="input"
                value={gatewayKeyId}
                onChange={(e) => setGatewayKeyId(e.target.value)}
                placeholder="rzp_live_..."
                style={{ marginTop: 6 }}
              />
            </label>

            <div style={{ display: "flex", gap: 8, flexWrap: "wrap" }}>
              <span className={`badge ${gatewayConfig?.hasKeySecret ? "active" : "pending"}`}>
                {gatewayConfig?.hasKeySecret ? `KEY SECRET SET (${gatewayConfig.keySecretMasked})` : "KEY SECRET NOT SET"}
              </span>
              <span className={`badge ${gatewayConfig?.hasWebhookSecret ? "active" : "pending"}`}>
                {gatewayConfig?.hasWebhookSecret ? "WEBHOOK SECRET SET" : "WEBHOOK SECRET NOT SET"}
              </span>
            </div>

            <input
              type="password"
              className="input"
              value={gatewayKeySecret}
              onChange={(e) => setGatewayKeySecret(e.target.value)}
              placeholder="Update Razorpay Key Secret (never displayed)"
            />
            <input
              type="password"
              className="input"
              value={gatewayWebhookSecret}
              onChange={(e) => setGatewayWebhookSecret(e.target.value)}
              placeholder="Update Razorpay Webhook Secret"
            />
            <button type="submit" className="btn-gold" disabled={busy}>
              {busy ? "Saving..." : "Save UPI & Gateway Config"}
            </button>
          </form>

          <div style={{ display: "grid", gap: 16 }}>
            <div className="glass-card" style={{ display: "grid", gap: 10 }}>
              <h3 className="font-display" style={{ color: "#d4af37", margin: 0 }}>
                Dynamic Plan UPI QR Generator
              </h3>
              <select
                className="input"
                value={previewPlan?.id || ""}
                onChange={(e) => setPreviewPlanId(e.target.value)}
              >
                {plans.map((p) => (
                  <option key={p.id} value={p.id}>
                    {p.name} ({p.billingCycle}) — {formatInr(p.priceInr)}
                  </option>
                ))}
              </select>
            </div>
            {previewPlan && (
              <UpiQrCard
                upiUri={buildUpiUri({
                  merchantUpiId: merchantUpiId || "primeclub@okaxis",
                  merchantDisplayName: merchantDisplayName || "PRIME CLUB",
                  amountInr: previewPlan.priceInr,
                  orderRef: `PCADMIN-${previewPlan.code}-${previewPlan.billingCycle.slice(0, 1)}`,
                  note: `${previewPlan.name} Membership`,
                })}
                orderRef={`PCADMIN-${previewPlan.code}-${previewPlan.billingCycle.slice(0, 1)}`}
                amountInr={previewPlan.priceInr}
                merchantUpiId={merchantUpiId || "primeclub@okaxis"}
              />
            )}
          </div>
        </div>
      )}

      {tab === "customers" && (
        <div style={{ display: "grid", gap: 20 }}>
          <div className="glass-card table-wrap">
            <h3 className="font-display" style={{ color: "#d4af37", marginTop: 0 }}>Customer Directory ({users.length})</h3>
            <table>
              <thead><tr><th>Member</th><th>Email</th><th>Code</th><th>Tier</th><th>Status</th></tr></thead>
              <tbody>
                {users.map((u) => (
                  <tr key={u.id}>
                    <td>{u.fullName}</td>
                    <td>{u.email}</td>
                    <td className="font-mono">{u.memberCode}</td>
                    <td>{u.membershipTier}</td>
                    <td><span className={`badge ${u.membershipStatus === "ACTIVE" ? "active" : "pending"}`}>{u.membershipStatus}</span></td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>

          <div className="glass-card table-wrap">
            <h3 className="font-display" style={{ color: "#d4af37", marginTop: 0 }}>Subscriptions ({subs.length})</h3>
            <table>
              <thead><tr><th>Customer</th><th>Plan</th><th>Cycle</th><th>Auto-Renew</th><th>Amount</th><th>Status</th><th>Renewal</th></tr></thead>
              <tbody>
                {subs.map((s) => (
                  <tr key={s.id}>
                    <td>{s.userName}</td>
                    <td>{s.planName}</td>
                    <td>{s.billingCycle}</td>
                    <td>{s.autoRenew ? "AutoPay" : "One-Time QR"}</td>
                    <td>{formatInr(s.amountInr)}</td>
                    <td><span className={`badge ${s.status === "ACTIVE" ? "active" : s.status === "PENDING" ? "pending" : "danger"}`}>{s.status}</span></td>
                    <td>{formatDate(s.nextBillingDate || s.currentPeriodEnd)}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>
      )}

      {tab === "ledger" && (
        <div className="glass-card table-wrap">
          <h3 className="font-display" style={{ color: "#d4af37", marginTop: 0 }}>All Payment & Refund Transactions</h3>
          <table>
            <thead><tr><th>Plan</th><th>Method</th><th>Amount</th><th>Status</th><th>Ref</th><th>Action</th></tr></thead>
            <tbody>
              {payments.map((p) => (
                <tr key={p.id}>
                  <td>{p.planName}</td>
                  <td>{p.paymentMethod.replace(/_/g, " ")}</td>
                  <td>{formatInr(p.amountInr)}</td>
                  <td><span className={`badge ${p.status === "CAPTURED" ? "active" : "danger"}`}>{p.status}</span></td>
                  <td className="font-mono">{p.razorpayPaymentId || p.id}</td>
                  <td>
                    {p.status === "CAPTURED" && (
                      <button className="btn-danger" onClick={() => issueRefund(p)}>
                        Issue Refund
                      </button>
                    )}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}

      {tab === "settings" && (
        <div className="grid-2">
          <form onSubmit={saveSettings} className="glass-card" style={{ display: "grid", gap: 12 }}>
            <h3 className="font-display" style={{ color: "#d4af37", margin: 0 }}>Website Settings</h3>
            <input className="input" value={brandTagline} onChange={(e) => setBrandTagline(e.target.value)} placeholder="Tagline" />
            <input className="input" value={supportEmail} onChange={(e) => setSupportEmail(e.target.value)} placeholder="Support Email" />
            <input className="input" value={conciergePhone} onChange={(e) => setConciergePhone(e.target.value)} placeholder="Concierge Phone" />
            <button className="btn-gold" type="submit">Save Settings</button>
          </form>

          <form onSubmit={sendNotification} className="glass-card" style={{ display: "grid", gap: 12 }}>
            <h3 className="font-display" style={{ color: "#d4af37", margin: 0 }}>Send Member Notification</h3>
            <select className="input" value={notifUserId} onChange={(e) => setNotifUserId(e.target.value)}>
              {users.map((u) => (
                <option key={u.id} value={u.userId}>{u.fullName} ({u.email})</option>
              ))}
            </select>
            <input className="input" value={notifTitle} onChange={(e) => setNotifTitle(e.target.value)} placeholder="Notification Title" required />
            <textarea className="input" rows={3} value={notifBody} onChange={(e) => setNotifBody(e.target.value)} placeholder="Message body" required />
            <button className="btn-outline" type="submit">Dispatch Notification</button>
          </form>
        </div>
      )}
    </div>
  );
}
