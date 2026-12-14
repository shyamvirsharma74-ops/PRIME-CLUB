import React, { useEffect, useState } from "react";
import { NavLink, Route, Routes, useNavigate } from "react-router-dom";
import { onAuthStateChanged, signInWithPopup, signOut, User } from "firebase/auth";
import {
  collection,
  doc,
  getDoc,
  onSnapshot,
  query,
  serverTimestamp,
  setDoc,
  updateDoc,
  where,
} from "firebase/firestore";
import { ADMIN_EMAIL, auth, db, FUNCTIONS_BASE_URL, googleProvider, isLivePaymentConfigured } from "./firebase";
import {
  Invoice,
  MembershipPlan,
  PaymentMandate,
  PaymentOrder,
  PaymentRecord,
  PlatformSetting,
  Subscription,
  UserProfile,
} from "./types";
import {
  AboutPage,
  AuthPortalPage,
  AutoPayPage,
  ContactPage,
  CustomerDashboardPage,
  HomePage,
  InvoicesPage,
  LegalPage,
  MembershipPlansPage,
  MyMembershipPage,
  PaymentHistoryPage,
  ProfilePage,
} from "./pages/CustomerPages";
import { AdminPortalPage } from "./pages/AdminPortal";

const DEFAULT_SETTINGS: PlatformSetting = {
  brandName: "PRIME CLUB",
  tagline: "EXPERIENCE THE PRIVILEGE.",
  supportEmail: "concierge@primeclub.luxury",
  conciergePhone: "+91 22 6900 9999",
  merchantUpiId: "primeclub@okaxis",
  merchantDisplayName: "PRIME CLUB",
  qrPaymentsEnabled: true,
  paymentMode: "TEST_SANDBOX",
  upiAutoPayEnabled: true,
  gstPercentage: 18,
};

export default function App() {
  const navigate = useNavigate();
  const [user, setUser] = useState<User | null>(null);
  const [profile, setProfile] = useState<UserProfile | null>(null);
  const [plans, setPlans] = useState<MembershipPlan[]>([]);
  const [subscriptions, setSubscriptions] = useState<Subscription[]>([]);
  const [paymentOrders, setPaymentOrders] = useState<PaymentOrder[]>([]);
  const [mandates, setMandates] = useState<PaymentMandate[]>([]);
  const [payments, setPayments] = useState<PaymentRecord[]>([]);
  const [invoices, setInvoices] = useState<Invoice[]>([]);
  const [settings, setSettings] = useState<PlatformSetting>(DEFAULT_SETTINGS);
  const [toast, setToast] = useState<string | null>(null);

  const isAdmin =
    Boolean(user) &&
    user?.email?.toLowerCase() === ADMIN_EMAIL &&
    Boolean(user?.emailVerified);

  useEffect(() => {
    const unsubPlans = onSnapshot(collection(db, "membership_plans"), (snap) => {
      const list = snap.docs
        .map((d) => ({ id: d.id, ...(d.data() as Omit<MembershipPlan, "id">) }))
        .sort((a, b) => a.sortOrder - b.sortOrder);
      setPlans(list);
    });
    const unsubSettings = onSnapshot(doc(db, "settings", "public"), (snap) => {
      if (snap.exists()) {
        setSettings({ ...DEFAULT_SETTINGS, ...(snap.data() as PlatformSetting) });
      }
    });
    return () => {
      unsubPlans();
      unsubSettings();
    };
  }, []);

  useEffect(() => {
    return onAuthStateChanged(auth, async (u) => {
      setUser(u);
      if (!u) {
        setProfile(null);
        setSubscriptions([]);
        setPaymentOrders([]);
        setMandates([]);
        setPayments([]);
        setInvoices([]);
        return;
      }
      const userRef = doc(db, "users", u.uid);
      const snap = await getDoc(userRef);
      if (!snap.exists()) {
        await setDoc(userRef, {
          userId: u.uid,
          fullName: u.displayName || "Prime Member",
          email: u.email || "member@primeclub.luxury",
          memberCode: `PC-${u.uid.slice(0, 6).toUpperCase()}`,
          membershipTier: "NONE",
          membershipStatus: "INACTIVE",
          role: "customer",
          createdAt: serverTimestamp(),
          updatedAt: serverTimestamp(),
        });
      }
    });
  }, []);

  useEffect(() => {
    if (!user) return;
    const u1 = onSnapshot(doc(db, "users", user.uid), (s) => {
      if (s.exists()) setProfile({ id: s.id, ...(s.data() as Omit<UserProfile, "id">) });
    });
    const u2 = onSnapshot(
      query(collection(db, "subscriptions"), where("userId", "==", user.uid)),
      (s) => setSubscriptions(s.docs.map((d) => ({ id: d.id, ...(d.data() as Omit<Subscription, "id">) })))
    );
    const u3 = onSnapshot(
      query(collection(db, "payment_mandates"), where("userId", "==", user.uid)),
      (s) => setMandates(s.docs.map((d) => ({ id: d.id, ...(d.data() as Omit<PaymentMandate, "id">) })))
    );
    const u4 = onSnapshot(
      query(collection(db, "payments"), where("userId", "==", user.uid)),
      (s) => setPayments(s.docs.map((d) => ({ id: d.id, ...(d.data() as Omit<PaymentRecord, "id">) })))
    );
    const u5 = onSnapshot(
      query(collection(db, "invoices"), where("userId", "==", user.uid)),
      (s) => setInvoices(s.docs.map((d) => ({ id: d.id, ...(d.data() as Omit<Invoice, "id">) })))
    );
    const u6 = onSnapshot(
      query(collection(db, "payment_orders"), where("userId", "==", user.uid)),
      (s) => setPaymentOrders(s.docs.map((d) => ({ id: d.id, ...(d.data() as Omit<PaymentOrder, "id">) })))
    );
    return () => {
      u1();
      u2();
      u3();
      u4();
      u5();
      u6();
    };
  }, [user]);

  async function handleGoogleLogin() {
    await signInWithPopup(auth, googleProvider);
    navigate("/dashboard");
  }

  async function handleCancelSubscription(sub: Subscription) {
    if (isLivePaymentConfigured && user && sub.mandateId) {
      const token = await user.getIdToken();
      const resp = await fetch(`${FUNCTIONS_BASE_URL}/v1/mandates/action`, {
        method: "POST",
        headers: { "Content-Type": "application/json", Authorization: `Bearer ${token}` },
        body: JSON.stringify({ mandateId: sub.mandateId, subscriptionId: sub.id, action: "REVOKE" }),
      });
      const data = await resp.json();
      if (!resp.ok) throw new Error(data.error || "Cancellation failed");
    } else {
      await updateDoc(doc(db, "subscriptions", sub.id), {
        status: "CANCELLED",
        autoRenew: false,
        cancelAtPeriodEnd: true,
        updatedAt: serverTimestamp(),
      });
      if (sub.mandateId) {
        await updateDoc(doc(db, "payment_mandates", sub.mandateId), {
          status: "REVOKED",
          updatedAt: serverTimestamp(),
        });
      }
    }
    setToast("Membership cancelled and AutoPay mandate revoked.");
  }

  async function handleMandateAction(m: PaymentMandate, status: "ACTIVE" | "PAUSED" | "REVOKED") {
    if (isLivePaymentConfigured && user) {
      const token = await user.getIdToken();
      const action = status === "PAUSED" ? "PAUSE" : status === "ACTIVE" ? "RESUME" : "REVOKE";
      const resp = await fetch(`${FUNCTIONS_BASE_URL}/v1/mandates/action`, {
        method: "POST",
        headers: { "Content-Type": "application/json", Authorization: `Bearer ${token}` },
        body: JSON.stringify({
          mandateId: m.id,
          subscriptionId: m.subscriptionId,
          action,
        }),
      });
      const data = await resp.json();
      if (!resp.ok) throw new Error(data.error || "Mandate update failed");
    } else {
      await updateDoc(doc(db, "payment_mandates", m.id), {
        status,
        updatedAt: serverTimestamp(),
      });
    }
    setToast(`Mandate updated to ${status}.`);
  }

  return (
    <div>
      <header className="nav-bar">
        <div className="container nav-inner">
          <NavLink to="/" className="font-display" style={{ color: "#f3d579", textDecoration: "none", fontWeight: 700, letterSpacing: "0.14em" }}>
            PRIME CLUB
          </NavLink>
          <nav className="nav-links">
            <NavLink className="nav-link" to="/">Home</NavLink>
            <NavLink className="nav-link" to="/about">About</NavLink>
            <NavLink className="nav-link" to="/plans">Plans</NavLink>
            {user ? (
              <>
                <NavLink className="nav-link" to="/dashboard">Dashboard</NavLink>
                <NavLink className="nav-link" to="/membership">Membership</NavLink>
                <NavLink className="nav-link" to="/autopay">AutoPay</NavLink>
                <NavLink className="nav-link" to="/payments">Payments</NavLink>
                <NavLink className="nav-link" to="/invoices">Invoices</NavLink>
                <NavLink className="nav-link" to="/profile">Profile</NavLink>
                {isAdmin && <NavLink className="nav-link" to="/admin">Admin</NavLink>}
                <button className="btn-outline" onClick={() => signOut(auth)}>Logout</button>
              </>
            ) : (
              <>
                <NavLink className="nav-link" to="/login">Login</NavLink>
                <NavLink className="btn-gold" to="/register">Register</NavLink>
              </>
            )}
            <NavLink className="nav-link" to="/contact">Contact</NavLink>
          </nav>
        </div>
      </header>

      <main className="container">
        {toast && (
          <div className="glass-card featured" style={{ marginTop: 18, padding: "12px 18px", display: "flex", justifyContent: "space-between", alignItems: "center" }}>
            <span>{toast}</span>
            <button className="btn-outline" onClick={() => setToast(null)}>Dismiss</button>
          </div>
        )}

        <Routes>
          <Route path="/" element={<HomePage plans={plans} settings={settings} user={user} />} />
          <Route path="/about" element={<AboutPage settings={settings} />} />
          <Route
            path="/plans"
            element={
              <MembershipPlansPage
                plans={plans}
                user={user}
                subscriptions={subscriptions}
                settings={settings}
                onNotify={setToast}
              />
            }
          />
          <Route path="/register" element={<AuthPortalPage mode="register" onGoogleLogin={handleGoogleLogin} />} />
          <Route path="/login" element={<AuthPortalPage mode="login" onGoogleLogin={handleGoogleLogin} />} />
          <Route path="/dashboard" element={user ? <CustomerDashboardPage profile={profile} subscriptions={subscriptions} mandates={mandates} payments={payments} /> : <AuthPortalPage mode="login" onGoogleLogin={handleGoogleLogin} />} />
          <Route path="/membership" element={user ? <MyMembershipPage subscriptions={subscriptions} onCancel={handleCancelSubscription} /> : <AuthPortalPage mode="login" onGoogleLogin={handleGoogleLogin} />} />
          <Route path="/autopay" element={user ? <AutoPayPage mandates={mandates} onMandateAction={handleMandateAction} /> : <AuthPortalPage mode="login" onGoogleLogin={handleGoogleLogin} />} />
          <Route
            path="/payments"
            element={
              user ? (
                <PaymentHistoryPage
                  payments={payments}
                  paymentOrders={paymentOrders}
                  user={user}
                  onNotify={setToast}
                />
              ) : (
                <AuthPortalPage mode="login" onGoogleLogin={handleGoogleLogin} />
              )
            }
          />
          <Route path="/invoices" element={user ? <InvoicesPage invoices={invoices} /> : <AuthPortalPage mode="login" onGoogleLogin={handleGoogleLogin} />} />
          <Route path="/profile" element={user ? <ProfilePage profile={profile} user={user} onNotify={setToast} /> : <AuthPortalPage mode="login" onGoogleLogin={handleGoogleLogin} />} />
          <Route path="/contact" element={<ContactPage user={user} settings={settings} onNotify={setToast} />} />
          <Route path="/terms" element={<LegalPage type="terms" />} />
          <Route path="/privacy" element={<LegalPage type="privacy" />} />
          <Route path="/admin" element={<AdminPortalPage isAdmin={isAdmin} adminUser={user} plans={plans} settings={settings} onNotify={setToast} />} />
        </Routes>
      </main>

      <footer style={{ borderTop: "1px solid #28241c", marginTop: 64, padding: "28px 0" }}>
        <div className="container" style={{ display: "flex", justifyContent: "space-between", flexWrap: "wrap", gap: 12, color: "#b8b0a2", fontSize: 13 }}>
          <span>© {new Date().getFullYear()} {settings.brandName} — {settings.tagline}</span>
          <div style={{ display: "flex", gap: 16 }}>
            <NavLink to="/terms" style={{ color: "#b8b0a2" }}>Terms & Conditions</NavLink>
            <NavLink to="/privacy" style={{ color: "#b8b0a2" }}>Privacy Policy</NavLink>
            <NavLink to="/contact" style={{ color: "#b8b0a2" }}>Contact Us</NavLink>
          </div>
        </div>
      </footer>
    </div>
  );
}
