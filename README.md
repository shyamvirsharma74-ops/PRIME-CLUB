# PRIME CLUB — Luxury Membership, Dynamic UPI QR & UPI AutoPay Platform

**Tagline:** *EXPERIENCE THE PRIVILEGE.*

PRIME CLUB is a unified cross-platform membership platform (Android Jetpack Compose + Responsive React Web Portal + Firebase Cloud Functions + Cloud Firestore + Razorpay UPI QR & UPI AutoPay) sharing a single Firebase project (`gen-lang-client-0050322184`) and named Firestore database (`ai-studio-android-primeclu-5652c158-57fa-45dc-8691-d1920d19d64e`).

---

## Architecture Overview

- **`/app`** — Android Kotlin + Jetpack Compose (Material 3 Black & Gold luxury UI, Credential Manager Google Sign-In, real-time Firestore streams, ZXing dynamic UPI QR code rendering, UPI AutoPay mandate authorization, digital GST receipts, notifications, and role-gated Admin Console).
- **`/web`** — Responsive React + TypeScript + Vite web portal with all 14 customer pages (`Home`, `About`, `Membership Plans`, `Register`, `Login`, `Customer Dashboard`, `My Membership`, `AutoPay Management`, `Payment History`, `Invoices`, `Profile`, `Contact Us`, `Terms & Conditions`, `Privacy Policy`) and the role-gated `/admin` panel with Merchant UPI & QR management.
- **`/functions`** — Firebase Cloud Functions (TypeScript + Express + Razorpay Node SDK) handling:
  - Dynamic UPI QR order creation (`POST /v1/orders/create`) and verified capture lookup (`POST /v1/orders/verify`)
  - Recurring UPI AutoPay subscription creation (`POST /v1/subscriptions/create`) and HMAC-SHA256 verification (`POST /v1/subscriptions/verify`)
  - Encrypted admin gateway configuration (`GET/POST /v1/admin/gateway-config`) using AES-256-GCM
  - Razorpay webhook reconciliation (`POST /v1/webhooks/razorpay`) for QR orders (`order.paid`, `payment.captured`, `qr_code.credited`) and recurring AutoPay mandates (`subscription.*`, `payment.failed`, `refund.processed`)
  - Upcoming renewal notification dispatch (`POST /v1/subscriptions/send-renewal-reminders`)
- **`/firestore.rules` & `/storage.rules`** — Zero-trust role- and owner-isolated security rules preventing self-activation of paid memberships/QR orders, blocking client reads/writes to encrypted gateway secrets (`admin_payment_config/gateway_secrets`), and isolating user PII.

---

## Security & Payment Rules

- Paid memberships **never** activate from client-side state. One-time UPI QR orders start in `QR_GENERATED` (or `VERIFICATION_PENDING` with customer UTR in Test Sandbox mode); AutoPay subscriptions start in `PENDING` / `PENDING_AUTH`.
- **One-Time QR vs AutoPay Separation**: Scanning a one-time UPI QR code pays only for that single order (`autoRenew: false`). Recurring billing requires enabling AutoPay separately via Razorpay Subscriptions so customers authorize an official UPI AutoPay mandate in Google Pay, PhonePe, Paytm, or BHIM.
- Live activation happens **only** after HMAC-SHA256 signature verification or Razorpay order capture verification inside Firebase Cloud Functions using atomic Firestore transactions (`db.runTransaction`) to prevent duplicate payment processing.
- Secret keys (`RAZORPAY_KEY_SECRET`, `RAZORPAY_WEBHOOK_SECRET`, `CONFIG_ENCRYPTION_KEY`) are stored exclusively in `functions/.env` or AES-256-GCM encrypted in `admin_payment_config/gateway_secrets`, and **never** shipped in Android APKs, Vite bundles, or public Firestore docs.
- When live gateway credentials are not yet configured, the platform runs in **clearly-labelled Test Sandbox Mode**, where pending QR orders and AutoPay mandates can be inspected and verified by an authenticated Administrator (`sshyamvir420@gmail.com`).

---

## Installation & Setup

### 1. Android App
1. Open the project in Android Studio or build via `./gradlew :app:assembleDebug`.
2. Google Sign-In uses Jetpack `CredentialManager` with the provisioned `app/google-services.json`.
3. Optional: Configure `PRIME_FUNCTIONS_BASE_URL` and `RAZORPAY_KEY_ID` (publishable key only) in **AI Studio Secrets** (or `.env`) once Cloud Functions are deployed.

### 2. Firebase Cloud Functions (UPI QR & AutoPay Backend)
```bash
cd functions
npm install
cp .env.example .env
# Fill in RAZORPAY_KEY_ID, RAZORPAY_KEY_SECRET, RAZORPAY_WEBHOOK_SECRET,
# CONFIG_ENCRYPTION_KEY (32-byte hex/base64), and RENEWAL_SCHEDULER_SECRET
npm run build
firebase deploy --only functions
```
After deployment, register your Razorpay Webhook URL in the Razorpay Dashboard:
`https://us-central1-gen-lang-client-0050322184.cloudfunctions.net/api/v1/webhooks/razorpay`
Subscribe to events:
- `order.paid`
- `payment.captured`
- `qr_code.credited`
- `subscription.authenticated`
- `subscription.activated`
- `subscription.charged`
- `subscription.halted`
- `subscription.cancelled`
- `payment.failed`
- `refund.processed`

> **Merchant Note:** Razorpay UPI AutoPay recurring mandates require Razorpay merchant onboarding and NPCI e-Mandate / UPI AutoPay activation on your live/test Razorpay merchant account.

### 3. Responsive Customer & Admin Website
```bash
cd web
npm install
cp .env.example .env
# Add your Firebase Web App API Key & App ID from Firebase Console -> Project Settings
# Add VITE_RAZORPAY_KEY_ID and VITE_FUNCTIONS_BASE_URL after deploying functions
npm run dev
```
To deploy to Firebase Hosting alongside Firestore & Storage rules:
```bash
cd web && npm run build && cd ..
firebase deploy --only hosting,firestore,storage
```
