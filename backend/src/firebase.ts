import admin from "firebase-admin";
import { getFirestore } from "firebase-admin/firestore";
import type { Request, Response, NextFunction } from "express";

const projectId = process.env.FIREBASE_PROJECT_ID || "gen-lang-client-0989360160";
const databaseId =
  process.env.FIRESTORE_DATABASE_ID || "ai-studio-android-facebook-e077c3b7-4313-41d8-8b2c-fb114ca0bbee";

if (!admin.apps.length) {
  admin.initializeApp({ projectId });
}

export const db = getFirestore(admin.app(), databaseId);
export const authAdmin = admin.auth();
export const messagingAdmin = admin.messaging();
export const serverTimestamp = () => admin.firestore.FieldValue.serverTimestamp();

export interface AuthedRequest extends Request {
  uid?: string;
  userEmail?: string;
}

export async function requireFirebaseAuth(
  req: AuthedRequest,
  res: Response,
  next: NextFunction
): Promise<void> {
  const header = req.headers.authorization || "";
  if (!header.startsWith("Bearer ")) {
    res.status(401).json({
      error: "UNAUTHENTICATED",
      message: "يرجى تسجيل الدخول بحساب Google أولًا (رمز Authorization مفقود).",
    });
    return;
  }
  const idToken = header.slice(7).trim();
  if (!idToken) {
    res.status(401).json({
      error: "UNAUTHENTICATED",
      message: "رمز المصادقة فارغ.",
    });
    return;
  }
  try {
    const decoded = await authAdmin.verifyIdToken(idToken);
    req.uid = decoded.uid;
    req.userEmail = decoded.email;
    next();
  } catch (err) {
    res.status(401).json({
      error: "INVALID_TOKEN",
      message: "انتهت صلاحية جلسة تسجيل الدخول. يرجى إعادة تسجيل الدخول.",
    });
  }
}
