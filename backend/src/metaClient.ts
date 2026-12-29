const GRAPH_VERSION = process.env.META_GRAPH_VERSION || "v21.0";
const GRAPH_BASE = `https://graph.facebook.com/${GRAPH_VERSION}`;

export const REQUIRED_META_SCOPES = [
  "public_profile",
  "pages_show_list",
  "pages_read_engagement",
  "pages_manage_posts",
  "pages_manage_engagement",
  "pages_messaging",
  "read_insights",
];

export interface MetaApiError extends Error {
  code?: number;
  subcode?: number;
  missingPermission?: string;
  setupHint?: string;
}

function buildMetaError(json: any, fallbackMessage: string): MetaApiError {
  const errObj = json?.error || {};
  const err = new Error(errObj.message || fallbackMessage) as MetaApiError;
  err.code = errObj.code;
  err.subcode = errObj.error_subcode;
  const msg = String(errObj.message || "");
  if (err.code === 200 || err.code === 10 || msg.toLowerCase().includes("permission")) {
    err.missingPermission = msg;
    err.setupHint =
      "أضف الصلاحية المطلوبة من لوحة Meta Developer ضمن App Review > Permissions and Features ثم أعد ربط حساب Facebook.";
  } else if (err.code === 190) {
    err.setupHint = "انتهت صلاحية رمز الوصول إلى Facebook. اضغط إعادة الاتصال بالصفحة.";
  }
  return err;
}

export function buildOAuthLoginUrl(state: string, redirectUri?: string): string {
  const appId = process.env.META_APP_ID;
  if (!appId) {
    throw new Error("META_APP_ID غير مضبوط على السيرفر.");
  }
  const cb = redirectUri || process.env.META_REDIRECT_URI || "fbaimanager://oauth/callback";
  const params = new URLSearchParams({
    client_id: appId,
    redirect_uri: cb,
    state,
    response_type: "code",
    scope: REQUIRED_META_SCOPES.join(","),
    auth_type: "rerequest",
  });
  return `https://www.facebook.com/${GRAPH_VERSION}/dialog/oauth?${params.toString()}`;
}

export async function exchangeCodeForLongLivedToken(code: string, redirectUri?: string): Promise<{
  accessToken: string;
  expiresInSec: number;
}> {
  const appId = process.env.META_APP_ID;
  const appSecret = process.env.META_APP_SECRET;
  if (!appId || !appSecret) {
    throw new Error("META_APP_ID أو META_APP_SECRET غير مضبوط على السيرفر.");
  }
  const cb = redirectUri || process.env.META_REDIRECT_URI || "fbaimanager://oauth/callback";

  const tokenParams = new URLSearchParams({
    client_id: appId,
    client_secret: appSecret,
    redirect_uri: cb,
    code,
  });
  const shortRes = await fetch(`${GRAPH_BASE}/oauth/access_token?${tokenParams.toString()}`);
  const shortJson: any = await shortRes.json();
  if (!shortRes.ok || !shortJson.access_token) {
    throw buildMetaError(shortJson, "فشل استبدال رمز OAuth برمز وصول Meta.");
  }

  // Exchange short-lived token for a long-lived (~60-day) token
  const longParams = new URLSearchParams({
    grant_type: "fb_exchange_token",
    client_id: appId,
    client_secret: appSecret,
    fb_exchange_token: shortJson.access_token,
  });
  const longRes = await fetch(`${GRAPH_BASE}/oauth/access_token?${longParams.toString()}`);
  const longJson: any = await longRes.json();
  if (!longRes.ok || !longJson.access_token) {
    return {
      accessToken: shortJson.access_token,
      expiresInSec: Number(shortJson.expires_in || 3600),
    };
  }
  return {
    accessToken: longJson.access_token,
    expiresInSec: Number(longJson.expires_in || 5184000),
  };
}

export async function fetchMeAndPermissions(userToken: string): Promise<{
  id: string;
  name: string;
  avatarUrl: string;
  grantedScopes: string[];
  missingScopes: string[];
}> {
  const meRes = await fetch(
    `${GRAPH_BASE}/me?fields=id,name,picture.type(large){url}&access_token=${encodeURIComponent(userToken)}`
  );
  const meJson: any = await meRes.json();
  if (!meRes.ok || !meJson.id) {
    throw buildMetaError(meJson, "فشل جلب بيانات حساب Facebook.");
  }

  const permRes = await fetch(
    `${GRAPH_BASE}/me/permissions?access_token=${encodeURIComponent(userToken)}`
  );
  const permJson: any = await permRes.json();
  const grantedScopes: string[] = Array.isArray(permJson?.data)
    ? permJson.data.filter((p: any) => p.status === "granted").map((p: any) => String(p.permission))
    : [];
  const missingScopes = REQUIRED_META_SCOPES.filter((s) => !grantedScopes.includes(s));

  return {
    id: String(meJson.id),
    name: String(meJson.name || "Facebook User"),
    avatarUrl: String(meJson.picture?.data?.url || ""),
    grantedScopes,
    missingScopes,
  };
}

export async function fetchManagedPages(userToken: string): Promise<any[]> {
  const fields = "id,name,category,access_token,tasks,followers_count,fan_count,picture.type(large){url}";
  const res = await fetch(
    `${GRAPH_BASE}/me/accounts?fields=${encodeURIComponent(fields)}&limit=50&access_token=${encodeURIComponent(userToken)}`
  );
  const json: any = await res.json();
  if (!res.ok) {
    throw buildMetaError(json, "فشل جلب صفحات Facebook Business.");
  }
  return Array.isArray(json.data) ? json.data : [];
}

export async function publishToFacebookPage(params: {
  pageId: string;
  pageToken: string;
  message: string;
  imageUrl?: string;
}): Promise<{ id: string; permalink?: string }> {
  const { pageId, pageToken, message, imageUrl } = params;
  const endpoint = imageUrl ? `${GRAPH_BASE}/${pageId}/photos` : `${GRAPH_BASE}/${pageId}/feed`;
  const body = new URLSearchParams({ access_token: pageToken });
  if (imageUrl) {
    body.set("url", imageUrl);
    body.set("caption", message);
  } else {
    body.set("message", message);
  }

  const res = await fetch(endpoint, { method: "POST", body });
  const json: any = await res.json();
  if (!res.ok || (!json.id && !json.post_id)) {
    throw buildMetaError(json, "فشل نشر المنشور عبر Meta Graph API.");
  }
  const postId = String(json.post_id || json.id);
  let permalink: string | undefined;
  try {
    const pRes = await fetch(
      `${GRAPH_BASE}/${encodeURIComponent(postId)}?fields=permalink_url&access_token=${encodeURIComponent(pageToken)}`
    );
    const pJson: any = await pRes.json();
    if (pJson?.permalink_url) permalink = String(pJson.permalink_url);
  } catch {
    permalink = undefined;
  }
  return { id: postId, permalink };
}

export async function fetchPageComments(pageId: string, pageToken: string): Promise<any[]> {
  const fields =
    "id,message,created_time,comments.limit(20){id,from,message,created_time,is_hidden}";
  const res = await fetch(
    `${GRAPH_BASE}/${encodeURIComponent(pageId)}/feed?fields=${encodeURIComponent(fields)}&limit=15&access_token=${encodeURIComponent(pageToken)}`
  );
  const json: any = await res.json();
  if (!res.ok) {
    throw buildMetaError(json, "تعذر جلب التعليقات (تأكد من صلاحية pages_read_engagement).");
  }
  const out: any[] = [];
  for (const post of json.data || []) {
    for (const c of post.comments?.data || []) {
      out.push({
        fbPostId: String(post.id),
        fbCommentId: String(c.id),
        authorName: String(c.from?.name || "مستخدم Facebook"),
        message: String(c.message || ""),
        commentDate: String(c.created_time || ""),
        hidden: Boolean(c.is_hidden),
      });
    }
  }
  return out;
}

export async function replyToComment(commentId: string, pageToken: string, message: string): Promise<string> {
  const body = new URLSearchParams({ message, access_token: pageToken });
  const res = await fetch(`${GRAPH_BASE}/${encodeURIComponent(commentId)}/replies`, {
    method: "POST",
    body,
  });
  const json: any = await res.json();
  if (!res.ok || !json.id) {
    throw buildMetaError(json, "تعذر إرسال الرد (تأكد من صلاحية pages_manage_engagement).");
  }
  return String(json.id);
}

export async function moderateComment(
  commentId: string,
  pageToken: string,
  action: "HIDE" | "UNHIDE" | "DELETE"
): Promise<void> {
  if (action === "DELETE") {
    const res = await fetch(
      `${GRAPH_BASE}/${encodeURIComponent(commentId)}?access_token=${encodeURIComponent(pageToken)}`,
      { method: "DELETE" }
    );
    const json: any = await res.json();
    if (!res.ok || json.success === false) {
      throw buildMetaError(json, "تعذر حذف التعليق (يتطلب صلاحية pages_manage_engagement).");
    }
    return;
  }
  const body = new URLSearchParams({
    is_hidden: action === "HIDE" ? "true" : "false",
    access_token: pageToken,
  });
  const res = await fetch(`${GRAPH_BASE}/${encodeURIComponent(commentId)}`, {
    method: "POST",
    body,
  });
  const json: any = await res.json();
  if (!res.ok) {
    throw buildMetaError(json, "تعذر تغيير حالة التعليق.");
  }
}

export async function fetchPageConversations(pageId: string, pageToken: string): Promise<any[]> {
  const fields = "id,updated_time,participants,messages.limit(5){id,from,message,created_time}";
  const res = await fetch(
    `${GRAPH_BASE}/${encodeURIComponent(pageId)}/conversations?fields=${encodeURIComponent(fields)}&limit=20&access_token=${encodeURIComponent(pageToken)}`
  );
  const json: any = await res.json();
  if (!res.ok) {
    throw buildMetaError(json, "تعذر جلب الرسائل (يتطلب صلاحية pages_messaging ومراجعة Meta).");
  }
  return Array.isArray(json.data) ? json.data : [];
}

export async function sendPageMessage(pageId: string, pageToken: string, recipientPsid: string, text: string): Promise<void> {
  const res = await fetch(`${GRAPH_BASE}/${encodeURIComponent(pageId)}/messages`, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({
      messaging_type: "RESPONSE",
      recipient: { id: recipientPsid },
      message: { text },
      access_token: pageToken,
    }),
  });
  const json: any = await res.json();
  if (!res.ok) {
    throw buildMetaError(
      json,
      "تعذر إرسال الرسالة (قد تكون خارج نافذة الرد 24 ساعة أو صلاحية pages_messaging غير مفعلة)."
    );
  }
}

export async function fetchPageInsights(pageId: string, pageToken: string, period: "WEEK" | "MONTH"): Promise<{
  reachCount: number;
  impressionsCount: number;
  engagementRate: number;
  seriesLabels: string[];
  seriesValues: number[];
}> {
  const metric = "page_impressions_unique,page_post_engagements";
  const graphPeriod = period === "WEEK" ? "day" : "days_28";
  const res = await fetch(
    `${GRAPH_BASE}/${encodeURIComponent(pageId)}/insights?metric=${encodeURIComponent(metric)}&period=${graphPeriod}&access_token=${encodeURIComponent(pageToken)}`
  );
  const json: any = await res.json();
  if (!res.ok) {
    throw buildMetaError(json, "تعذر جلب الإحصائيات التفصيلية (يتطلب صلاحية read_insights).");
  }
  const metrics = Array.isArray(json.data) ? json.data : [];
  const reachMetric = metrics.find((m: any) => m.name === "page_impressions_unique");
  const engMetric = metrics.find((m: any) => m.name === "page_post_engagements");
  const values: any[] = reachMetric?.values || [];
  const lastValues = values.slice(-7);
  const reachCount = lastValues.reduce((sum, v) => sum + Number(v.value || 0), 0);
  const engValues: any[] = engMetric?.values || [];
  const engagements = engValues.slice(-7).reduce((sum, v) => sum + Number(v.value || 0), 0);
  const engagementRate = reachCount > 0 ? Number(((engagements / reachCount) * 100).toFixed(2)) : 0;

  return {
    reachCount,
    impressionsCount: reachCount,
    engagementRate,
    seriesLabels: lastValues.map((v) => String(v.end_time || "").slice(5, 10)),
    seriesValues: lastValues.map((v) => Number(v.value || 0)),
  };
}
