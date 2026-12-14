import { Timestamp } from "firebase/firestore";

export interface UserProfile {
  id: string;
  userId: string;
  fullName: string;
  email: string;
  phone?: string;
  city?: string;
  memberCode: string;
  membershipTier: "NONE" | "SILVER" | "GOLD" | "BLACK";
  membershipStatus: string;
  activePlanId?: string;
  activeSubscriptionId?: string;
  photoUrl?: string;
  role: string;
  createdAt?: Timestamp;
  updatedAt?: Timestamp;
}

export interface MembershipPlan {
  id: string;
  code: "SILVER" | "GOLD" | "BLACK";
  name: string;
  tagline: string;
  billingCycle: "MONTHLY" | "YEARLY";
  priceInr: number;
  currency: "INR";
  razorpayPlanId?: string;
  features: string[];
  active: boolean;
  featured: boolean;
  sortOrder: number;
}

export interface Subscription {
  id: string;
  userId: string;
  userEmail: string;
  userName: string;
  planId: string;
  planCode: string;
  planName: string;
  billingCycle: string;
  amountInr: number;
  status: string;
  razorpaySubscriptionId?: string;
  mandateId?: string;
  autoRenew: boolean;
  cancelAtPeriodEnd: boolean;
  startDate?: Timestamp;
  currentPeriodEnd?: Timestamp;
  nextBillingDate?: Timestamp;
  createdAt?: Timestamp;
}

export interface PaymentOrder {
  id: string;
  orderRef: string;
  userId: string;
  userName: string;
  userEmail: string;
  planId: string;
  planCode: string;
  planName: string;
  billingCycle: string;
  subtotalInr: number;
  taxInr: number;
  amountInr: number;
  currency: string;
  merchantUpiId: string;
  upiUri: string;
  paymentMethod: string;
  razorpayOrderId?: string;
  razorpayQrId?: string;
  razorpayPaymentId?: string;
  utrReference?: string;
  subscriptionId?: string;
  invoiceId?: string;
  status: string;
  failureReason?: string;
  expiresAt?: Timestamp;
  paidAt?: Timestamp;
  createdAt?: Timestamp;
}

export interface PaymentMandate {
  id: string;
  userId: string;
  subscriptionId: string;
  planName: string;
  upiId: string;
  upiApp: string;
  razorpayMandateId?: string;
  maxAmountInr: number;
  frequency: string;
  status: string;
  shortUrl?: string;
  retryCount?: number;
  lastFailureReason?: string;
  nextDebitAt?: Timestamp;
  lastDebitAt?: Timestamp;
}

export interface PaymentRecord {
  id: string;
  userId: string;
  subscriptionId: string;
  orderId?: string;
  mandateId?: string;
  invoiceId?: string;
  planName: string;
  amountInr: number;
  currency: string;
  paymentMethod: string;
  upiApp?: string;
  razorpayPaymentId?: string;
  razorpayOrderId?: string;
  status: string;
  failureReason?: string;
  refundAmountInr?: number;
  paidAt?: Timestamp;
  createdAt?: Timestamp;
}

export interface Invoice {
  id: string;
  invoiceNumber: string;
  userId: string;
  customerName: string;
  customerEmail: string;
  subscriptionId: string;
  paymentId: string;
  planName: string;
  billingCycle: string;
  paymentMethod?: string;
  paymentReference?: string;
  orderRef?: string;
  subtotalInr: number;
  taxInr: number;
  totalInr: number;
  currency: string;
  status: string;
  issuedAt?: Timestamp;
}

export interface PlatformSetting {
  brandName: string;
  tagline: string;
  supportEmail: string;
  conciergePhone: string;
  merchantUpiId?: string;
  merchantDisplayName?: string;
  razorpayPublicKeyId?: string;
  qrPaymentsEnabled?: boolean;
  paymentMode: "TEST_SANDBOX" | "LIVE";
  upiAutoPayEnabled: boolean;
  gstPercentage: number;
}

export interface AdminGatewayConfig {
  provider: string;
  keyId?: string;
  keySecretMasked?: string;
  hasKeySecret?: boolean;
  hasWebhookSecret?: boolean;
  merchantUpiId?: string;
  merchantDisplayName?: string;
  qrPaymentsEnabled?: boolean;
  upiAutoPayEnabled?: boolean;
  mode?: "TEST_SANDBOX" | "LIVE";
  updatedBy?: string;
}

export function formatInr(amount: number): string {
  return new Intl.NumberFormat("en-IN", {
    style: "currency",
    currency: "INR",
    maximumFractionDigits: 0,
  }).format(amount);
}

export function formatDate(ts?: Timestamp): string {
  if (!ts) return "Pending";
  return ts.toDate().toLocaleDateString("en-IN", {
    day: "2-digit",
    month: "short",
    year: "numeric",
  });
}

export function buildUpiUri(params: {
  merchantUpiId: string;
  merchantDisplayName: string;
  amountInr: number;
  orderRef: string;
  note: string;
}): string {
  const qs = new URLSearchParams({
    pa: params.merchantUpiId.trim() || "primeclub@okaxis",
    pn: params.merchantDisplayName.trim() || "PRIME CLUB",
    tr: params.orderRef.trim(),
    tn: params.note.trim(),
    am: Number(params.amountInr).toFixed(2),
    cu: "INR",
  });
  return `upi://pay?${qs.toString()}`;
}
