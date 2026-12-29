import "dotenv/config";
import express from "express";
import cors from "cors";
import helmet from "helmet";
import crypto from "crypto";
import { z } from "zod";
import { db, messagingAdmin, requireFirebaseAuth, serverTimestamp, type AuthedRequest } from "./firebase";
import { decryptSecret, encryptSecret, safeCompare } from "./crypto";
import {
  REQUIRED_META_SCOPES,
  buildOAuthLoginUrl,
  exchangeCodeForLongLivedToken,
  fetchManagedPages,
  fetchMeAndPermissions,
  fetchPageComments,
  fetchPageConversations,
  fetchPageInsights,
  moderateComment,
  publishToFacebookPage,
  replyToComment,
  sendPageMessage,
  type MetaApiError,
} from "./metaClient";
import { generateServerAiText } from "./geminiService";

const app = express();
app.use(helmet());
app.use(express.json({ limit: "2mb" }));

const allowedOrigins = (process.env.CORS_ALLOWED_ORIGINS || "")
  .split(",")
  .map((s) => s.trim())
  .filter(Boolean);

app.use(
  cors({
    origin: (origin, callback) => {
      if (!origin || allowedOrigins.includes(origin)) {
        callback(null, true);
      } else {
        callback(new Error("CORS policy blocked this origin"));
      }
    },
    credentials: true,
  })
);

function handleRouteError(res: express.Response, err: unknown): void {
  const e = err as MetaApiError;
  res.status(e.code === 190 ? 401 : e.code === 200 || e.code === 10 ? 403 : 500).json({
    error: e.code ? `META_${e.code}` : "SERVER_ERROR",
    message: e.message || "حدث خطأ غير متوقع في الخادم.",
    missingPermission: e.missingPermission || null,
    setupHint: e.setupHint || null,
  });
}

async function getUserToken(uid: string): Promise<string> {
  const doc = await db.collection("server_tokens").doc(`user_${uid}`).get();
  if (!doc.exists) {
    throw new Error("لا يوجد اتصال Facebook نشط لهذا الحساب. يرجى ربط حسابك أولًا.");
  }
  const encrypted = doc.data()?.encryptedAccessToken as string | undefined;
  if (!encrypted) throw new Error("رمز الوصول غير متوفر في الخزينة المشفرة.");
  return decryptSecret(encrypted);
}

async function getPageToken(uid: string, pageId: string): Promise<string> {
  const doc = await db.collection("server_tokens").doc(`page_${uid}_${pageId}`).get();
  if (!doc.exists) {
    throw new Error("رمز الوصول للصفحة غير متوفر. أعد مزامنة الصفحات من الإعدادات.");
  }
  const encrypted = doc.data()?.encryptedAccessToken as string | undefined;
  if (!encrypted) throw new Error("رمز الوصول للصفحة تالف. أعد ربط Facebook.");
  return decryptSecret(encrypted);
}

async function writeActivityLog(entry: {
  userId: string;
  pageId?: string;
  pageName?: string;
  postType?: string;
  action: string;
  status: "PENDING" | "SCHEDULED" | "PUBLISHED" | "FAILED" | "CANCELLED";
  permalink?: string;
  reason?: string;
}): Promise<void> {
  await db.collection("activity_logs").add({
    ...entry,
    postCreatedAtLabel: new Date().toISOString().slice(0, 16).replace("T", " "),
    publishedAtLabel: entry.status === "PUBLISHED" ? new Date().toISOString().slice(0, 16).replace("T", " ") : "",
    createdAt: serverTimestamp(),
    updatedAt: serverTimestamp(),
  });
}

// Health check
app.get("/health", (_req, res) => {
  res.json({
    ok: true,
    service: "facebook-ai-manager-backend",
    metaConfigured: Boolean(process.env.META_APP_ID && process.env.META_APP_SECRET),
    encryptionConfigured: Boolean(process.env.TOKEN_ENCRYPTION_KEY),
  });
});

// 1. Start official Meta OAuth 2.0 flow
app.post("/api/meta/oauth/start", requireFirebaseAuth, async (req: AuthedRequest, res) => {
  try {
    const schema = z.object({ redirectUri: z.string().url().optional() });
    const parsed = schema.safeParse(req.body || {});
    const state = crypto.randomBytes(24).toString("hex");
    await db.collection("server_tokens").doc(`oauth_state_${state}`).set({
      uid: req.uid,
      createdAt: serverTimestamp(),
    });
    const loginUrl = buildOAuthLoginUrl(state, parsed.success ? parsed.data.redirectUri : undefined);
    res.json({ loginUrl, state, requiredScopes: REQUIRED_META_SCOPES });
  } catch (err) {
    handleRouteError(res, err);
  }
});

// 2. Exchange OAuth authorization code (server-side only; META_APP_SECRET never leaves Cloud Run)
app.post("/api/meta/oauth/exchange", requireFirebaseAuth, async (req: AuthedRequest, res) => {
  try {
    const schema = z.object({
      code: z.string().min(1),
      state: z.string().min(1),
      redirectUri: z.string().optional(),
    });
    const body = schema.parse(req.body);
    const stateRef = db.collection("server_tokens").doc(`oauth_state_${body.state}`);
    const stateDoc = await stateRef.get();
    if (!stateDoc.exists || stateDoc.data()?.uid !== req.uid) {
      res.status(403).json({ error: "INVALID_STATE", message: "فشل التحقق من حالة OAuth (state)." });
      return;
    }
    await stateRef.delete();

    const { accessToken, expiresInSec } = await exchangeCodeForLongLivedToken(body.code, body.redirectUri);
    const me = await fetchMeAndPermissions(accessToken);
    const uid = req.uid!;

    // Store encrypted user token strictly in server_tokens (denied to all clients)
    await db.collection("server_tokens").doc(`user_${uid}`).set({
      uid,
      encryptedAccessToken: encryptSecret(accessToken),
      expiresAtMs: Date.now() + expiresInSec * 1000,
      updatedAt: serverTimestamp(),
    });

    // Save safe public connection metadata
    await db.collection("connected_accounts").doc(`meta_${uid}`).set(
      {
        userId: uid,
        fbUserId: me.id,
        fbUserName: me.name,
        fbAvatarUrl: me.avatarUrl,
        connectionStatus: me.missingScopes.length === REQUIRED_META_SCOPES.length ? "REAUTH_REQUIRED" : "CONNECTED",
        grantedScopes: me.grantedScopes,
        missingScopes: me.missingScopes,
        tokenExpiresAt: new Date(Date.now() + expiresInSec * 1000),
        createdAt: serverTimestamp(),
        updatedAt: serverTimestamp(),
      },
      { merge: true }
    );

    const pages = await syncUserPagesInternal(uid, accessToken);
    await writeActivityLog({
      userId: uid,
      action: `تم ربط حساب Facebook (${me.name}) ومزامنة ${pages.length} صفحة`,
      status: "PUBLISHED",
    });

    res.json({
      connected: true,
      fbUserName: me.name,
      grantedScopes: me.grantedScopes,
      missingScopes: me.missingScopes,
      pagesCount: pages.length,
    });
  } catch (err) {
    handleRouteError(res, err);
  }
});

async function syncUserPagesInternal(uid: string, userToken: string): Promise<any[]> {
  const pages = await fetchManagedPages(userToken);
  for (let i = 0; i < pages.length; i++) {
    const p = pages[i];
    const pageId = String(p.id);
    if (p.access_token) {
      await db.collection("server_tokens").doc(`page_${uid}_${pageId}`).set({
        uid,
        pageId,
        encryptedAccessToken: encryptSecret(String(p.access_token)),
        updatedAt: serverTimestamp(),
      });
    }
    const pageDocId = `${uid}_${pageId}`.replace(/[^a-zA-Z0-9_\-]/g, "_");
    await db.collection("facebook_pages").doc(pageDocId).set(
      {
        userId: uid,
        pageId,
        pageName: String(p.name || "Facebook Page"),
        category: String(p.category || ""),
        pictureUrl: String(p.picture?.data?.url || ""),
        followersCount: Number(p.followers_count ?? p.fan_count ?? 0),
        fanCount: Number(p.fan_count ?? 0),
        selected: i === 0,
        autoPublishEnabled: false,
        pageTasks: Array.isArray(p.tasks) ? p.tasks.map(String) : [],
        createdAt: serverTimestamp(),
        updatedAt: serverTimestamp(),
      },
      { merge: true }
    );
  }
  return pages;
}

// 3. Sync managed pages
app.post("/api/meta/pages/sync", requireFirebaseAuth, async (req: AuthedRequest, res) => {
  try {
    const uid = req.uid!;
    const userToken = await getUserToken(uid);
    const pages = await syncUserPagesInternal(uid, userToken);
    res.json({ synced: true, count: pages.length });
  } catch (err) {
    handleRouteError(res, err);
  }
});

// 4. Disconnect Meta account safely
app.post("/api/meta/disconnect", requireFirebaseAuth, async (req: AuthedRequest, res) => {
  try {
    const uid = req.uid!;
    await db.collection("server_tokens").doc(`user_${uid}`).delete();
    const pageTokens = await db.collection("server_tokens").where("uid", "==", uid).get();
    const batch = db.batch();
    pageTokens.docs.forEach((d) => batch.delete(d.ref));
    await batch.commit();

    const accRef = db.collection("connected_accounts").doc(`meta_${uid}`);
    const accSnap = await accRef.get();
    if (accSnap.exists) {
      await accRef.update({ connectionStatus: "DISCONNECTED", updatedAt: serverTimestamp() });
    }
    await writeActivityLog({ userId: uid, action: "تم فصل حساب Facebook وحذف الرموز المشفرة", status: "CANCELLED" });
    res.json({ disconnected: true });
  } catch (err) {
    handleRouteError(res, err);
  }
});

// 5. Immediate publish to real Facebook Page
app.post("/api/meta/posts/publish-now", requireFirebaseAuth, async (req: AuthedRequest, res) => {
  try {
    const schema = z.object({
      scheduledPostId: z.string().min(1).max(128),
    });
    const { scheduledPostId } = schema.parse(req.body);
    const uid = req.uid!;
    const result = await executeScheduledPost(scheduledPostId, uid);
    res.json(result);
  } catch (err) {
    handleRouteError(res, err);
  }
});

// 6. Sync real comments
app.post("/api/meta/comments/sync", requireFirebaseAuth, async (req: AuthedRequest, res) => {
  try {
    const { pageId } = z.object({ pageId: z.string().min(1) }).parse(req.body);
    const uid = req.uid!;
    const pageToken = await getPageToken(uid, pageId);
    const comments = await fetchPageComments(pageId, pageToken);

    for (const c of comments) {
      const docId = `${uid}_${c.fbCommentId}`.replace(/[^a-zA-Z0-9_\-]/g, "_").slice(0, 120);
      await db.collection("comments").doc(docId).set(
        {
          userId: uid,
          pageId,
          fbCommentId: c.fbCommentId,
          fbPostId: c.fbPostId,
          authorName: c.authorName,
          message: c.message,
          commentDate: c.commentDate,
          category: "GENERAL",
          replied: false,
          hidden: c.hidden,
          permissionStatus: "AVAILABLE",
          createdAt: serverTimestamp(),
          updatedAt: serverTimestamp(),
        },
        { merge: true }
      );
    }
    res.json({ synced: true, count: comments.length });
  } catch (err) {
    handleRouteError(res, err);
  }
});

// 7. Reply or moderate comment
app.post("/api/meta/comments/reply", requireFirebaseAuth, async (req: AuthedRequest, res) => {
  try {
    const body = z
      .object({
        commentDocId: z.string().min(1),
        pageId: z.string().min(1),
        fbCommentId: z.string().min(1),
        replyText: z.string().min(1).max(2000),
      })
      .parse(req.body);
    const uid = req.uid!;
    const pageToken = await getPageToken(uid, body.pageId);
    await replyToComment(body.fbCommentId, pageToken, body.replyText);
    await db.collection("comments").doc(body.commentDocId).update({
      replyText: body.replyText,
      replied: true,
      updatedAt: serverTimestamp(),
    });
    await writeActivityLog({
      userId: uid,
      pageId: body.pageId,
      action: "تم الرد على تعليق عبر Meta Graph API",
      status: "PUBLISHED",
    });
    res.json({ replied: true });
  } catch (err) {
    handleRouteError(res, err);
  }
});

app.post("/api/meta/comments/moderate", requireFirebaseAuth, async (req: AuthedRequest, res) => {
  try {
    const body = z
      .object({
        commentDocId: z.string().min(1),
        pageId: z.string().min(1),
        fbCommentId: z.string().min(1),
        action: z.enum(["HIDE", "UNHIDE", "DELETE"]),
      })
      .parse(req.body);
    const uid = req.uid!;
    const pageToken = await getPageToken(uid, body.pageId);
    await moderateComment(body.fbCommentId, pageToken, body.action);
    if (body.action === "DELETE") {
      await db.collection("comments").doc(body.commentDocId).delete();
    } else {
      await db.collection("comments").doc(body.commentDocId).update({
        hidden: body.action === "HIDE",
        updatedAt: serverTimestamp(),
      });
    }
    res.json({ ok: true, action: body.action });
  } catch (err) {
    handleRouteError(res, err);
  }
});

// 8. Sync & reply to Messenger conversations (respecting 24-hour Meta policy window)
app.post("/api/meta/messages/sync", requireFirebaseAuth, async (req: AuthedRequest, res) => {
  try {
    const { pageId } = z.object({ pageId: z.string().min(1) }).parse(req.body);
    const uid = req.uid!;
    const pageToken = await getPageToken(uid, pageId);
    const conversations = await fetchPageConversations(pageId, pageToken);
    const now = Date.now();
    const twentyFourHoursMs = 24 * 60 * 60 * 1000;

    for (const conv of conversations) {
      const lastMsg = conv.messages?.data?.[0];
      const participant = (conv.participants?.data || []).find((p: any) => String(p.id) !== pageId);
      const msgEpoch = lastMsg?.created_time ? Date.parse(lastMsg.created_time) : now;
      const withinReplyWindow = now - msgEpoch <= twentyFourHoursMs;
      const docId = `${uid}_${conv.id}`.replace(/[^a-zA-Z0-9_\-]/g, "_").slice(0, 120);
      await db.collection("messages").doc(docId).set(
        {
          userId: uid,
          pageId,
          conversationId: String(conv.id),
          senderName: String(participant?.name || lastMsg?.from?.name || "عميل Messenger"),
          senderPsid: String(participant?.id || ""),
          lastMessage: String(lastMsg?.message || ""),
          category: "GENERAL",
          replied: false,
          withinReplyWindow,
          lastMessageAtEpochMs: msgEpoch,
          createdAt: serverTimestamp(),
          updatedAt: serverTimestamp(),
        },
        { merge: true }
      );
    }
    res.json({ synced: true, count: conversations.length });
  } catch (err) {
    handleRouteError(res, err);
  }
});

app.post("/api/meta/messages/reply", requireFirebaseAuth, async (req: AuthedRequest, res) => {
  try {
    const body = z
      .object({
        messageDocId: z.string().min(1),
        pageId: z.string().min(1),
        recipientPsid: z.string().min(1),
        replyText: z.string().min(1).max(2000),
      })
      .parse(req.body);
    const uid = req.uid!;
    const msgSnap = await db.collection("messages").doc(body.messageDocId).get();
    if (!msgSnap.exists || msgSnap.data()?.userId !== uid) {
      res.status(404).json({ error: "NOT_FOUND", message: "المحادثة غير موجودة." });
      return;
    }
    if (msgSnap.data()?.withinReplyWindow === false) {
      res.status(403).json({
        error: "WINDOW_EXPIRED",
        message: "انتهت نافذة الرد الرسمية من Meta (24 ساعة). لا يمكن إرسال رسالة تلقائية خارج النافذة.",
      });
      return;
    }
    const pageToken = await getPageToken(uid, body.pageId);
    await sendPageMessage(body.pageId, pageToken, body.recipientPsid, body.replyText);
    await msgSnap.ref.update({
      lastReplyText: body.replyText,
      replied: true,
      updatedAt: serverTimestamp(),
    });
    res.json({ sent: true });
  } catch (err) {
    handleRouteError(res, err);
  }
});

// 9. Sync real insights analytics
app.post("/api/meta/analytics/sync", requireFirebaseAuth, async (req: AuthedRequest, res) => {
  try {
    const body = z
      .object({ pageId: z.string().min(1), period: z.enum(["WEEK", "MONTH"]).default("WEEK") })
      .parse(req.body);
    const uid = req.uid!;
    const pageToken = await getPageToken(uid, body.pageId);
    const insights = await fetchPageInsights(body.pageId, pageToken, body.period);
    const pageDoc = await db.collection("facebook_pages").doc(`${uid}_${body.pageId}`.replace(/[^a-zA-Z0-9_\-]/g, "_")).get();
    const followers = Number(pageDoc.data()?.followersCount || 0);
    const docId = `${uid}_${body.pageId}_${body.period}`.replace(/[^a-zA-Z0-9_\-]/g, "_");
    await db.collection("analytics").doc(docId).set(
      {
        userId: uid,
        pageId: body.pageId,
        period: body.period,
        followersCount: followers,
        postsCount: 0,
        reachCount: insights.reachCount,
        impressionsCount: insights.impressionsCount,
        engagementRate: insights.engagementRate,
        seriesLabels: insights.seriesLabels,
        seriesValues: insights.seriesValues,
        insightsPermissionAvailable: true,
        createdAt: serverTimestamp(),
        updatedAt: serverTimestamp(),
      },
      { merge: true }
    );
    res.json({ synced: true, insights });
  } catch (err) {
    handleRouteError(res, err);
  }
});

// 10. Transactional idempotent post publisher used by BOTH immediate publish & Cloud Scheduler
async function executeScheduledPost(postId: string, expectedUid?: string): Promise<any> {
  const postRef = db.collection("scheduled_posts").doc(postId);
  const lockedData = await db.runTransaction(async (tx) => {
    const snap = await tx.get(postRef);
    if (!snap.exists) throw new Error("المنشور غير موجود.");
    const data = snap.data()!;
    if (expectedUid && data.userId !== expectedUid) throw new Error("غير مصرح لك بنشر هذا المنشور.");
    if (data.status === "PUBLISHED" || data.status === "PUBLISHING" || data.status === "CANCELLED") {
      return null; // Already handled — prevent duplicate publishing!
    }
    tx.update(postRef, { status: "PUBLISHING", updatedAt: serverTimestamp() });
    return data;
  });

  if (!lockedData) {
    return { skipped: true, reason: "المنشور قيد النشر أو منشور مسبقًا." };
  }

  const uid = String(lockedData.userId);
  const pageId = String(lockedData.pageId);
  try {
    const settingsSnap = await db.collection("automation_settings").doc(uid).get();
    if (settingsSnap.exists && settingsSnap.data()?.globalAutomationPaused === true && !expectedUid) {
      await postRef.update({
        status: "SCHEDULED",
        errorMessage: "تم إيقاف الأتمتة مؤقتًا من الإعدادات.",
        updatedAt: serverTimestamp(),
      });
      return { skipped: true, reason: "Automation paused" };
    }

    const pageToken = await getPageToken(uid, pageId);
    let content = String(lockedData.content || "");
    if (lockedData.hashtags) {
      content = `${content}\n\n${String(lockedData.hashtags)}`;
    }

    const published = await publishToFacebookPage({
      pageId,
      pageToken,
      message: content,
      imageUrl: lockedData.imageUrl || undefined,
    });

    await postRef.update({
      status: "PUBLISHED",
      fbPostId: published.id,
      publishedPermalink: published.permalink || "",
      errorMessage: "",
      updatedAt: serverTimestamp(),
    });

    await db.collection("published_posts").add({
      userId: uid,
      pageId,
      pageName: String(lockedData.pageName || ""),
      fbPostId: published.id,
      content: String(lockedData.content || ""),
      postType: String(lockedData.postType || "TEXT"),
      permalink: published.permalink || "",
      imageUrl: String(lockedData.imageUrl || ""),
      likesCount: 0,
      commentsCount: 0,
      sharesCount: 0,
      reachCount: 0,
      publishedAtEpochMs: Date.now(),
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    });

    await writeActivityLog({
      userId: uid,
      pageId,
      pageName: String(lockedData.pageName || ""),
      postType: String(lockedData.postType || "TEXT"),
      action: "تم نشر المنشور فعليًا على صفحة Facebook",
      status: "PUBLISHED",
      permalink: published.permalink || "",
    });

    // Optional FCM notification if user registered a token
    const userDoc = await db.collection("users").doc(uid).get();
    const fcmToken = userDoc.data()?.fcmToken as string | undefined;
    if (fcmToken) {
      await messagingAdmin.send({
        token: fcmToken,
        notification: {
          title: "تم نشر المنشور بنجاح",
          body: `تم النشر على ${String(lockedData.pageName || "صفحتك")}`,
        },
      }).catch(() => undefined);
    }

    return { published: true, fbPostId: published.id, permalink: published.permalink };
  } catch (err) {
    const e = err as MetaApiError;
    const reason = e.setupHint ? `${e.message} — ${e.setupHint}` : e.message || "فشل النشر";
    await postRef.update({
      status: "FAILED",
      errorMessage: reason.slice(0, 950),
      updatedAt: serverTimestamp(),
    });
    await writeActivityLog({
      userId: uid,
      pageId,
      pageName: String(lockedData.pageName || ""),
      postType: String(lockedData.postType || "TEXT"),
      action: "فشل نشر المنشور التلقائي",
      status: "FAILED",
      reason: reason.slice(0, 950),
    });
    throw err;
  }
}

// 11. Cloud Scheduler job endpoint (runs even when user's phone is off)
app.post("/api/jobs/run-scheduled", async (req, res) => {
  const configuredSecret = process.env.SCHEDULER_SECRET || "";
  const providedSecret = String(req.headers["x-scheduler-secret"] || "");
  if (!configuredSecret || !safeCompare(providedSecret, configuredSecret)) {
    res.status(401).json({ error: "UNAUTHORIZED_SCHEDULER" });
    return;
  }
  try {
    const nowMs = Date.now();
    const dueSnap = await db
      .collection("scheduled_posts")
      .where("status", "==", "SCHEDULED")
      .where("scheduledForEpochMs", "<=", nowMs)
      .limit(20)
      .get();

    const summary = { checked: dueSnap.size, published: 0, failed: 0, skipped: 0 };
    for (const doc of dueSnap.docs) {
      try {
        const result = await executeScheduledPost(doc.id);
        if (result.published) summary.published++;
        else summary.skipped++;
      } catch {
        summary.failed++;
      }
    }
    res.json({ ok: true, summary });
  } catch (err) {
    handleRouteError(res, err);
  }
});

// 12. Optional Server-side AI drafting endpoint for Cloud Scheduler / background automations
app.post("/api/ai/background-draft", requireFirebaseAuth, async (req: AuthedRequest, res) => {
  try {
    const { topic, dialect } = z
      .object({
        topic: z.string().min(2).max(500),
        dialect: z.enum(["STANDARD_AR", "EGYPTIAN_AR", "MIXED"]).default("EGYPTIAN_AR"),
      })
      .parse(req.body);
    const dialectInstruction =
      dialect === "EGYPTIAN_AR" ? "باللهجة المصرية الجذابة والطبيعية" : "باللغة العربية الفصحى التسويقية";
    const text = await generateServerAiText(
      `اكتب منشور فيسبوك تسويقي احترافي ومبتكر بدون تكرار ${dialectInstruction} حول الموضوع التالي:\n${topic}`
    );
    res.json({ text });
  } catch (err) {
    handleRouteError(res, err);
  }
});

const port = Number(process.env.PORT || 8080);
app.listen(port, () => {
  console.log(`Facebook AI Manager Backend listening on port ${port}`);
});
