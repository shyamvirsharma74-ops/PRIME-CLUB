import { initializeApp } from "firebase/app";
import { getAuth, GoogleAuthProvider } from "firebase/auth";
import { getFirestore } from "firebase/firestore";

const firebaseConfig = {
  apiKey: import.meta.env.VITE_FIREBASE_API_KEY || "",
  authDomain:
    import.meta.env.VITE_FIREBASE_AUTH_DOMAIN ||
    "gen-lang-client-0050322184.firebaseapp.com",
  projectId:
    import.meta.env.VITE_FIREBASE_PROJECT_ID || "gen-lang-client-0050322184",
  storageBucket:
    import.meta.env.VITE_FIREBASE_STORAGE_BUCKET ||
    "gen-lang-client-0050322184.firebasestorage.app",
  messagingSenderId:
    import.meta.env.VITE_FIREBASE_MESSAGING_SENDER_ID || "568789765121",
  appId: import.meta.env.VITE_FIREBASE_APP_ID || "",
};

export const FIRESTORE_DATABASE_ID =
  import.meta.env.VITE_FIRESTORE_DATABASE_ID ||
  "ai-studio-android-primeclu-5652c158-57fa-45dc-8691-d1920d19d64e";

export const FUNCTIONS_BASE_URL =
  import.meta.env.VITE_FUNCTIONS_BASE_URL || "UNCONFIGURED";
export const RAZORPAY_KEY_ID =
  import.meta.env.VITE_RAZORPAY_KEY_ID || "UNCONFIGURED";

export const isLivePaymentConfigured =
  FUNCTIONS_BASE_URL.startsWith("https://") &&
  RAZORPAY_KEY_ID !== "UNCONFIGURED" &&
  Boolean(RAZORPAY_KEY_ID);

export const app = initializeApp(firebaseConfig);
export const auth = getAuth(app);
export const googleProvider = new GoogleAuthProvider();
// Always connect to the exact provisioned named Firestore database shared with Android
export const db = getFirestore(app, FIRESTORE_DATABASE_ID);

export const ADMIN_EMAIL = "sshyamvir420@gmail.com";
