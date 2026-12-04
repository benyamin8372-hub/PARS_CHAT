const TELEGRAM_API = "https://api.telegram.org";
const GEMINI_API = "https://generativelanguage.googleapis.com/v1beta/models";

function tehranDate() {
  const parts = new Intl.DateTimeFormat("en-CA", {
    timeZone: "Asia/Tehran",
    year: "numeric",
    month: "2-digit",
    day: "2-digit",
  }).formatToParts(new Date());
  const p = Object.fromEntries(parts.map((x) => [x.type, x.value]));
  return `${p.year}-${p.month}-${p.day}`;
}

async function telegram(env, method, payload) {
  const response = await fetch(`${TELEGRAM_API}/bot${env.TELEGRAM_BOT_TOKEN}/${method}`, {
    method: "POST",
    headers: { "content-type": "application/json" },
    body: JSON.stringify(payload),
  });
  const data = await response.json();
  if (!response.ok || !data.ok) {
    throw new Error(`Telegram ${method} failed: ${data.description || response.status}`);
  }
  return data.result;
}

async function sendText(env, chatId, text) {
  const chunks = [];
  for (let i = 0; i < text.length; i += 3900) chunks.push(text.slice(i, i + 3900));
  for (const chunk of chunks) {
    await telegram(env, "sendMessage", {
      chat_id: chatId,
      text: chunk,
      disable_web_page_preview: true,
    });
  }
}

async function geminiReply(env, history, prompt) {
  const model = env.GEMINI_MODEL || "gemini-3.8-flash";
  const contents = [
    ...history,
    { role: "user", parts: [{ text: prompt }] },
  ];
  const response = await fetch(
    `${GEMINI_API}/${encodeURIComponent(model)}:generateContent?key=${encodeURIComponent(env.GEMINI_API_KEY)}`,
    {
      method: "POST",
      headers: { "content-type": "application/json", "x-goog-api-key": env.GEMINI_API_KEY },
      body: JSON.stringify({
        systemInstruction: {
          parts: [{
            text: "تو BENTECH هستی؛ یک دستیار هوش مصنوعی فارسی‌زبان. طبیعی، دقیق، روشن و محترمانه پاسخ بده. خودت را انسان واقعی معرفی نکن. اگر پاسخ را نمی‌دانی، صادقانه بگو. پاسخ را متناسب با سؤال کوتاه یا مفصل تنظیم کن."
          }]
        },
        contents,
        generationConfig: { temperature: 0.8, maxOutputTokens: 900 }
      }),
    }
  );
  const data = await response.json();
  if (!response.ok) {
    const message = data?.error?.message || `Gemini API error ${response.status}`;
    throw new Error(message);
  }
  const answer = (data?.candidates?.[0]?.content?.parts || [])
    .map((part) => part.text || "")
    .join("")
    .trim();
  if (!answer) throw new Error("Gemini returned an empty response");
  return answer;
}

async function handleMessage(env, message) {
  const chatId = String(message.chat?.id ?? "");
  const senderId = String(message.from?.id ?? "");
  const allowedId = String(env.TELEGRAM_CHAT_ID ?? "");

  // This bot is private: ignore every account except the configured owner.
  if (!allowedId || chatId !== allowedId || senderId !== allowedId) return;
  if (message.chat?.type !== "private" || !message.text) return;

  const text = message.text.trim();
  if (!text) return;

  if (text.startsWith("/start")) {
    await sendText(env, chatId,
      "سلام! من BENTECH هستم، دستیار هوش مصنوعی تو.\n\nمی‌توانی فارسی و طبیعی با من گفت‌وگو کنی. سهمیه روزانه: ۱۰ پیام.\n\nدستورها:\n/usage ـ مشاهده سهمیه\n/reset ـ پاک‌کردن حافظه گفت‌وگو\n/help ـ راهنما"
    );
    return;
  }
  if (text.startsWith("/help")) {
    await sendText(env, chatId, "پیامت را به‌صورت عادی بفرست تا پاسخ بدهم. هر روز ۱۰ پیام مجاز داری. برای دیدن سهمیه /usage و برای شروع گفت‌وگوی تازه /reset را بفرست.");
    return;
  }

  const day = tehranDate();
  const usageKey = `usage:${allowedId}:${day}`;
  const historyKey = `history:${allowedId}`;

  if (text.startsWith("/usage")) {
    const count = Number(await env.STATE.get(usageKey) || "0");
    await sendText(env, chatId, `مصرف امروز: ${count} از ۱۰ پیام\nباقی‌مانده: ${Math.max(0, 10 - count)} پیام`);
    return;
  }
  if (text.startsWith("/reset")) {
    await env.STATE.delete(historyKey);
    await sendText(env, chatId, "حافظه گفت‌وگو پاک شد. می‌توانیم از ابتدا شروع کنیم.");
    return;
  }

  const used = Number(await env.STATE.get(usageKey) || "0");
  if (used >= 10) {
    await sendText(env, chatId, "سهمیه امروزت تمام شده است. شمارنده هر روز به وقت تهران به‌صورت خودکار صفر می‌شود.");
    return;
  }

  await telegram(env, "sendChatAction", { chat_id: chatId, action: "typing" });
  try {
    const history = JSON.parse(await env.STATE.get(historyKey) || "[]");
    const answer = await geminiReply(env, history, text);
    const updatedHistory = [
      ...history,
      { role: "user", parts: [{ text }] },
      { role: "model", parts: [{ text: answer }] },
    ].slice(-12);
    await env.STATE.put(historyKey, JSON.stringify(updatedHistory), { expirationTtl: 60 * 60 * 24 * 30 });
    await env.STATE.put(usageKey, String(used + 1), { expirationTtl: 60 * 60 * 48 });
    await sendText(env, chatId, answer);
  } catch (error) {
    console.error("BENTECH request failed:", error?.message || error);
    await sendText(env, chatId, "فعلاً نتوانستم پاسخ را از سرویس هوش مصنوعی دریافت کنم. سهمیه‌ات برای این خطا کم نشد؛ کمی بعد دوباره امتحان کن.");
  }
}

export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    if (url.pathname === "/health" && request.method === "GET") {
      return Response.json({ ok: true, service: "BENTECH AI webhook" });
    }
    if (url.pathname !== "/telegram" || request.method !== "POST") {
      return new Response("Not found", { status: 404 });
    }
    const suppliedSecret = request.headers.get("X-Telegram-Bot-Api-Secret-Token") || "";
    if (!env.WEBHOOK_SECRET || suppliedSecret !== env.WEBHOOK_SECRET) {
      return new Response("Unauthorized", { status: 401 });
    }
    try {
      const update = await request.json();
      if (update.message) await handleMessage(env, update.message);
      return new Response("OK");
    } catch (error) {
      console.error("Webhook processing failed:", error?.message || error);
      return new Response("Internal error", { status: 500 });
    }
  },
};
