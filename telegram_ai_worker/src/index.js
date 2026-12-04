const MODEL_DEFAULT = "gemini-3.8-flash";
const DAILY_LIMIT = 10;
const MAX_HISTORY = 6;
const SESSION_TTL = 60 * 60;
const WAIT_TTL = 120;

function tehranDate() {
  const parts = new Intl.DateTimeFormat("en-CA", {
    timeZone: "Asia/Tehran",
    year: "numeric",
    month: "2-digit",
    day: "2-digit"
  }).formatToParts(new Date());
  const p = Object.fromEntries(parts.map(x => [x.type, x.value]));
  return p.year + "-" + p.month + "-" + p.day;
}

async function telegram(env, method, payload) {
  const response = await fetch("https://api.telegram.org/bot" + env.TELEGRAM_BOT_TOKEN + "/" + method, {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(payload)
  });
  const data = await response.json();
  if (!response.ok || !data.ok) {
    throw new Error(data.description || "Telegram API error " + response.status);
  }
  return data.result;
}

async function sendText(env, chatId, text, replyMarkup) {
  for (let i = 0; i < text.length; i += 3900) {
    const payload = {
      chat_id: chatId,
      text: text.slice(i, i + 3900),
      disable_web_page_preview: true
    };
    if (replyMarkup && i === 0) payload.reply_markup = replyMarkup;
    await telegram(env, "sendMessage", payload);
  }
}

function menuKeyboard() {
  return {
    keyboard: [
      [{ text: "🎭 چت ناشناس" }, { text: "⏭ نفر بعدی" }],
      [{ text: "🛑 پایان چت" }, { text: "🚩 گزارش و مسدودسازی" }]
    ],
    resize_keyboard: true,
    is_persistent: true
  };
}

function sessionKey(id) {
  return "anon:session:" + id;
}

async function getSession(env, id) {
  try {
    const value = await env.STATE.get(sessionKey(id));
    return value ? JSON.parse(value) : null;
  } catch {
    return null;
  }
}

async function putSession(env, id, value) {
  await env.STATE.put(sessionKey(id), JSON.stringify(value), { expirationTtl: SESSION_TTL });
}

async function clearSession(env, id) {
  await env.STATE.delete(sessionKey(id));
}

async function startAnonymousSearch(env, chatId) {
  const own = await getSession(env, chatId);
  if (own && own.status === "matched" && own.peer) {
    await sendText(env, chatId, "هم‌اکنون به یک نفر متصل هستی. برای پایان چت «پایان چت» را بزن.", menuKeyboard());
    return;
  }
  if (own && own.status === "waiting") {
    const activeWaitingId = await env.STATE.get("anon:waiting");
    if (activeWaitingId === chatId) {
      await sendText(env, chatId, "هنوز در صف انتظار هستی؛ به‌محض پیدا شدن نفر دیگر وصل می‌شوی.", menuKeyboard());
      return;
    }
    await clearSession(env, chatId);
  }

  const waitingId = await env.STATE.get("anon:waiting");
  if (waitingId && waitingId !== chatId) {
    const waitingSession = await getSession(env, waitingId);
    const blockedA = await env.STATE.get("anon:block:" + chatId + ":" + waitingId);
    const blockedB = await env.STATE.get("anon:block:" + waitingId + ":" + chatId);

    if (waitingSession && waitingSession.status === "waiting" && !blockedA && !blockedB) {
      await putSession(env, chatId, { status: "matched", peer: waitingId, since: Date.now() });
      await putSession(env, waitingId, { status: "matched", peer: chatId, since: Date.now() });
      await env.STATE.delete("anon:waiting");
      await sendText(env, waitingId, "✅ یک نفر به تو وصل شد. می‌توانی گفت‌وگو را شروع کنی.", menuKeyboard());
      await sendText(env, chatId, "✅ وصل شدی! پیام‌هایت برای طرف مقابل ناشناس ارسال می‌شوند.", menuKeyboard());
      return;
    }
  }

  await putSession(env, chatId, { status: "waiting", since: Date.now() });
  await env.STATE.put("anon:waiting", chatId, { expirationTtl: WAIT_TTL });
  await sendText(env, chatId, "🔎 وارد صف انتظار شدی. وقتی کاربر دیگری آماده باشد، به‌صورت تصادفی وصل می‌شوید. برای لغو «پایان چت» را بزن.", menuKeyboard());
}

async function endAnonymousChat(env, chatId, reason) {
  const own = await getSession(env, chatId);
  if (own && own.status === "waiting") {
    const waitingId = await env.STATE.get("anon:waiting");
    if (waitingId === chatId) await env.STATE.delete("anon:waiting");
    await clearSession(env, chatId);
    await sendText(env, chatId, reason || "صف انتظار لغو شد.", menuKeyboard());
    return;
  }
  if (own && own.status === "matched" && own.peer) {
    const peer = own.peer;
    const other = await getSession(env, peer);
    await clearSession(env, chatId);
    if (other && other.peer === chatId) await clearSession(env, peer);
    await sendText(env, chatId, reason || "ارتباط پایان یافت.", menuKeyboard());
    await sendText(env, peer, "طرف مقابل ارتباط را پایان داد. برای گفت‌وگوی تازه «چت ناشناس» را بزن.", menuKeyboard());
    return;
  }
  await clearSession(env, chatId);
  await sendText(env, chatId, "در حال حاضر در صف یا گفت‌وگویی نیستی.", menuKeyboard());
}

async function reportAndBlock(env, chatId) {
  const own = await getSession(env, chatId);
  if (!own || own.status !== "matched" || !own.peer) {
    await sendText(env, chatId, "برای گزارش، ابتدا باید در یک گفت‌وگوی ناشناس باشی.", menuKeyboard());
    return;
  }
  const peer = own.peer;
  await env.STATE.put("anon:block:" + chatId + ":" + peer, "1", { expirationTtl: 60 * 60 * 24 * 180 });
  await endAnonymousChat(env, chatId, "🚩 کاربر مسدود شد و گزارش برای بررسی ثبت شد.");
  const adminId = String(env.TELEGRAM_CHAT_ID || "");
  if (adminId) {
    try {
      await sendText(env, adminId, "گزارش چت ناشناس ثبت شد. شناسه گزارش‌دهنده: " + chatId + " | شناسه کاربر گزارش‌شده: " + peer);
    } catch (error) {
      console.error("Report notification error:", error && error.message);
    }
  }
}

async function routeAnonymousMessage(env, chatId, text) {
  const own = await getSession(env, chatId);
  if (!own || own.status !== "matched" || !own.peer) return false;
  const peerSession = await getSession(env, own.peer);
  if (!peerSession || peerSession.status !== "matched" || peerSession.peer !== chatId) {
    await clearSession(env, chatId);
    await sendText(env, chatId, "ارتباط قبلی دیگر فعال نیست. برای اتصال تازه «چت ناشناس» را بزن.", menuKeyboard());
    return true;
  }
  if (text.startsWith("/")) {
    await sendText(env, chatId, "برای ارسال پیام، متن معمولی بفرست. دستورهای /stop و /report هم فعال‌اند.", menuKeyboard());
    return true;
  }
  await telegram(env, "sendMessage", {
    chat_id: own.peer,
    text: "💬 " + text.slice(0, 3900),
    disable_web_page_preview: true
  });
  return true;
}

async function geminiReply(env, history, prompt) {
  if (!env.GEMINI_API_KEY) throw new Error("GEMINI_API_KEY is not configured");
  const model = env.GEMINI_MODEL || MODEL_DEFAULT;
  const response = await fetch(
    "https://generativelanguage.googleapis.com/v1beta/models/" + encodeURIComponent(model) + ":generateContent",
    {
      method: "POST",
      headers: { "Content-Type": "application/json", "x-goog-api-key": env.GEMINI_API_KEY },
      body: JSON.stringify({
        systemInstruction: {
          parts: [{
            text: "تو BENTECH هستی؛ یک دستیار هوش مصنوعی فارسی‌زبان. طبیعی، دقیق، روشن و محترمانه پاسخ بده. خودت را انسان واقعی معرفی نکن. اگر پاسخ را نمی‌دانی، صادقانه بگو. پاسخ را متناسب با سؤال کوتاه یا مفصل تنظیم کن."
          }]
        },
        contents: [...history, { role: "user", parts: [{ text: prompt }] }],
        generationConfig: { temperature: 0.8, maxOutputTokens: 1024 }
      })
    }
  );
  const data = await response.json();
  if (!response.ok) throw new Error("Gemini API error " + response.status + ": " + (data?.error?.message || "unknown"));
  const answer = (data?.candidates?.[0]?.content?.parts || []).map(part => part.text || "").join("").trim();
  if (!answer) throw new Error("Gemini returned an empty response");
  return answer;
}

async function handleMessage(env, message) {
  const chatId = String(message.chat?.id ?? "");
  if (!chatId || message.chat?.type !== "private") return;
  if (typeof message.text !== "string") {
    await sendText(env, chatId, "فعلاً فقط پیام متنی در چت ناشناس پشتیبانی می‌شود.", menuKeyboard());
    return;
  }

  const text = message.text.trim();
  if (!text) return;

  if (text === "/start") {
    await sendText(env, chatId,
      "سلام! من BENTECH هستم.\n\nبرای گفت‌وگوی ناشناس با کاربران دیگری که ربات را Start کرده‌اند، «چت ناشناس» را بزن. هویت و نام کاربری تلگرامت برای طرف مقابل ارسال نمی‌شود.\n\nقواعد: اطلاعات شخصی، شماره تلفن، نشانی یا اطلاعات مدرسه را نفرست. در صورت مزاحمت گزارش و مسدودسازی کن. فقط متن پشتیبانی می‌شود.\n\nدستیار هوش مصنوعی شخصی برای مدیر ربات فعال است.",
      menuKeyboard()
    );
    return;
  }

  if (text === "🎭 چت ناشناس" || text === "/anon" || text === "/search" || text === "/next" || text === "⏭ نفر بعدی") {
    if (text === "/next" || text === "⏭ نفر بعدی") {
      await endAnonymousChat(env, chatId, "ارتباط قبلی پایان یافت.");
    }
    await startAnonymousSearch(env, chatId);
    return;
  }

  if (text === "🛑 پایان چت" || text === "/stop" || text === "/cancel") {
    await endAnonymousChat(env, chatId);
    return;
  }

  if (text === "🚩 گزارش و مسدودسازی" || text === "/report") {
    await reportAndBlock(env, chatId);
    return;
  }

  if (text === "/help") {
    await sendText(env, chatId, "🎭 /anon — ورود به چت ناشناس\n⏭ /next — پایان و جست‌وجوی نفر بعدی\n🛑 /stop — پایان ارتباط\n🚩 /report — گزارش و مسدودسازی طرف مقابل\n\nچت ناشناس فقط پیام متنی دارد. اطلاعات هویتی و شخصی نفرست.", menuKeyboard());
    return;
  }

  const inAnonymousChat = await routeAnonymousMessage(env, chatId, text);
  if (inAnonymousChat) return;

  const adminId = String(env.TELEGRAM_CHAT_ID || "");
  if (chatId !== adminId) {
    await sendText(env, chatId, "برای شروع گفت‌وگوی ناشناس، «چت ناشناس» را بزن. برای راهنما /help را بفرست.", menuKeyboard());
    return;
  }

  const date = tehranDate();
  const usageKey = "usage:" + adminId + ":" + date;
  const historyKey = "history:" + adminId;

  if (text === "/usage") {
    const count = Number(await env.STATE.get(usageKey) || "0");
    await sendText(env, chatId, "مصرف امروز: " + count + " از " + DAILY_LIMIT + " پیام\nباقی‌مانده: " + Math.max(0, DAILY_LIMIT - count) + " پیام", menuKeyboard());
    return;
  }
  if (text === "/reset") {
    await env.STATE.delete(historyKey);
    await sendText(env, chatId, "حافظه گفت‌وگو پاک شد.", menuKeyboard());
    return;
  }

  const used = Number(await env.STATE.get(usageKey) || "0");
  if (used >= DAILY_LIMIT) {
    await sendText(env, chatId, "سهمیه روزانه دستیار هوش مصنوعی تمام شده است.", menuKeyboard());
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
    const updated = [...history, { role: "user", parts: [{ text }] }, { role: "model", parts: [{ text: answer }] }].slice(-MAX_HISTORY);
    await env.STATE.put(historyKey, JSON.stringify(updated), { expirationTtl: 60 * 60 * 24 * 30 });
    await env.STATE.put(usageKey, String(used + 1), { expirationTtl: 60 * 60 * 48 });
    await sendText(env, chatId, answer, menuKeyboard());
  } catch (error) {
    console.error("BENTECH AI error:", error?.message || error);
    await sendText(env, chatId, "سرویس هوش مصنوعی فعلاً در دسترس نیست یا سهمیه آن تمام شده است. چت ناشناس همچنان قابل استفاده است.", menuKeyboard());
  }
}

export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    if (request.method === "GET" && url.pathname === "/health") {
      return Response.json({ ok: true, service: "BENTECH AI + Anonymous Chat" });
    }
    if (request.method !== "POST" || url.pathname !== "/telegram") return new Response("Not found", { status: 404 });

    const supplied = request.headers.get("X-Telegram-Bot-Api-Secret-Token") || "";
    if (!env.WEBHOOK_SECRET || supplied !== env.WEBHOOK_SECRET) return new Response("Unauthorized", { status: 401 });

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
