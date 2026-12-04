const MODEL_DEFAULT = "gemini-3.8-flash";
const DAILY_LIMIT = 10;
const MAX_HISTORY = 6;

function tehranDate() {
  const parts = new Intl.DateTimeFormat("en-CA", {
    timeZone: "Asia/Tehran",
    year: "numeric",
    month: "2-digit",
    day: "2-digit"
  }).formatToParts(new Date());
  const p = Object.fromEntries(parts.map(x => [x.type, x.value]));
  return `${p.year}-${p.month}-${p.day}`;
}

async function telegram(env, method, payload) {
  const response = await fetch(
    `https://api.telegram.org/bot${env.TELEGRAM_BOT_TOKEN}/${method}`,
    {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify(payload)
    }
  );
  const data = await response.json();
  if (!response.ok || !data.ok) {
    throw new Error(data.description || `Telegram API error ${response.status}`);
  }
  return data.result;
}

async function sendText(env, chatId, text) {
  for (let i = 0; i < text.length; i += 3900) {
    await telegram(env, "sendMessage", {
      chat_id: chatId,
      text: text.slice(i, i + 3900),
      disable_web_page_preview: true
    });
  }
}

async function geminiReply(env, history, prompt) {
  const model = env.GEMINI_MODEL || MODEL_DEFAULT;
  const response = await fetch(
    `https://generativelanguage.googleapis.com/v1beta/models/${encodeURIComponent(model)}:generateContent`,
    {
      method: "POST",
      headers: {
        "Content-Type": "application/json",
        "x-goog-api-key": env.GEMINI_API_KEY
      },
      body: JSON.stringify({
        systemInstruction: {
          parts: [{
            text: "تو BENTECH هستی؛ یک دستیار هوش مصنوعی فارسی‌زبان. طبیعی، دقیق، روشن و محترمانه پاسخ بده. خودت را انسان واقعی معرفی نکن. اگر پاسخ را نمی‌دانی، صادقانه بگو. پاسخ را متناسب با سؤال کوتاه یا مفصل تنظیم کن."
          }]
        },
        contents: [
          ...history,
          { role: "user", parts: [{ text: prompt }] }
        ],
        generationConfig: {
          temperature: 0.8,
          maxOutputTokens: 2048
        }
      })
    }
  );

  const data = await response.json();
  if (!response.ok) {
    throw new Error(data?.error?.message || `Gemini API error ${response.status}`);
  }

  const answer = (data?.candidates?.[0]?.content?.parts || [])
    .map(part => part.text || "")
    .join("")
    .trim();

  if (!answer) throw new Error("Gemini returned an empty response");
  return answer;
}

async function handleMessage(env, message) {
  const chatId = String(message.chat?.id ?? "");
  const allowedId = String(env.TELEGRAM_CHAT_ID ?? "");

  if (!allowedId || chatId !== allowedId || message.chat?.type !== "private") return;
  if (typeof message.text !== "string") return;

  const text = message.text.trim();
  if (!text) return;

  if (text === "/start") {
    await sendText(env, chatId,
      "سلام! من BENTECH هستم، دستیار هوش مصنوعی تو.\n\nمی‌توانی فارسی و طبیعی با من گفت‌وگو کنی. سهمیه روزانه: ۱۰ پیام.\n\nدستورها:\n/usage ـ مشاهده سهمیه\n/reset ـ پاک‌کردن حافظه گفت‌وگو\n/help ـ راهنما"
    );
    return;
  }

  if (text === "/help") {
    await sendText(env, chatId,
      "پیامت را به‌صورت عادی بفرست تا پاسخ بدهم. هر روز ۱۰ پیام مجاز داری. برای دیدن سهمیه /usage و برای شروع گفت‌وگوی تازه /reset را بفرست."
    );
    return;
  }

  const date = tehranDate();
  const usageKey = `usage:${allowedId}:${date}`;
  const historyKey = `history:${allowedId}`;

  if (text === "/usage") {
    const count = Number(await env.STATE.get(usageKey) || "0");
    await sendText(env, chatId,
      `مصرف امروز: ${count} از ${DAILY_LIMIT} پیام\nباقی‌مانده: ${Math.max(0, DAILY_LIMIT - count)} پیام`
    );
    return;
  }

  if (text === "/reset") {
    await env.STATE.delete(historyKey);
    await sendText(env, chatId, "حافظه گفت‌وگو پاک شد. می‌توانیم از ابتدا شروع کنیم.");
    return;
  }

  const used = Number(await env.STATE.get(usageKey) || "0");
  if (used >= DAILY_LIMIT) {
    await sendText(env, chatId, "سهمیه امروزت تمام شده است. شمارنده هر روز به وقت تهران صفر می‌شود.");
    return;
  }

  try {
    await telegram(env, "sendChatAction", { chat_id: chatId, action: "typing" });
    let history = [];
    try {
      history = JSON.parse(await env.STATE.get(historyKey) || "[]");
      if (!Array.isArray(history)) history = [];
    } catch {
      history = [];
    }

    const answer = await geminiReply(env, history, text);
    const updated = [
      ...history,
      { role: "user", parts: [{ text }] },
      { role: "model", parts: [{ text: answer }] }
    ].slice(-MAX_HISTORY);

    await env.STATE.put(historyKey, JSON.stringify(updated), {
      expirationTtl: 60 * 60 * 24 * 30
    });
    await env.STATE.put(usageKey, String(used + 1), {
      expirationTtl: 60 * 60 * 48
    });
    await sendText(env, chatId, answer);
  } catch (error) {
    console.error("BENTECH error:", error?.message || error);
    await sendText(env, chatId,
      "فعلاً نتوانستم پاسخ را از سرویس هوش مصنوعی دریافت کنم. سهمیه‌ات برای این خطا کم نشد؛ کمی بعد دوباره امتحان کن."
    );
  }
}

export default {
  async fetch(request, env) {
    const url = new URL(request.url);

    if (request.method === "GET" && url.pathname === "/health") {
      return Response.json({ ok: true, service: "BENTECH AI webhook" });
    }

    if (request.method !== "POST" || url.pathname !== "/telegram") {
      return new Response("Not found", { status: 404 });
    }

    const supplied = request.headers.get("X-Telegram-Bot-Api-Secret-Token") || "";
    if (!env.WEBHOOK_SECRET || supplied !== env.WEBHOOK_SECRET) {
      return new Response("Unauthorized", { status: 401 });
    }

    try {
      const update = await request.json();
      if (update.message) await handleMessage(env, update.message);
      return new Response("OK");
    } catch (error) {
      console.error("Webhook error:", error?.message || error);
      return new Response("Internal error", { status: 500 });
    }
  }
};
