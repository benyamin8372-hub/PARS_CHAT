import "dotenv/config";
import fs from "node:fs/promises";
import path from "node:path";
import { fileURLToPath } from "node:url";

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const DATA_FILE = path.join(__dirname, "..", "data.json");
const TOKEN = process.env.TELEGRAM_BOT_TOKEN;
const ADMIN_ID = String(process.env.ADMIN_TELEGRAM_ID || "");
const GEMINI_KEY = process.env.GEMINI_API_KEY || "";
const GEMINI_MODEL = process.env.GEMINI_MODEL || "gemini-3.8-flash";
const DAILY_LIMIT = Math.max(1, Number(process.env.DAILY_AI_LIMIT || 10));
const API = "https://api.telegram.org/bot" + TOKEN;

if (!TOKEN) {
  console.error("Missing TELEGRAM_BOT_TOKEN. Copy .env.example to .env and configure it.");
  process.exit(1);
}

const freshStore = () => ({ users: {}, rooms: {}, nextRoomId: 1000 });
let store = freshStore();
let offset = 0;
let saving = Promise.resolve();
const rate = new Map();

async function loadStore() {
  try {
    const raw = await fs.readFile(DATA_FILE, "utf8");
    const parsed = JSON.parse(raw);
    store = { ...freshStore(), ...parsed };
  } catch (e) {
    if (e.code !== "ENOENT") console.error("Data load error:", e.message);
  }
}

function saveStore() {
  const snapshot = JSON.stringify(store, null, 2);
  saving = saving.then(async () => {
    const tmp = DATA_FILE + ".tmp";
    await fs.writeFile(tmp, snapshot, "utf8");
    await fs.rename(tmp, DATA_FILE);
  }).catch(e => console.error("Data save error:", e.message));
  return saving;
}

async function tg(method, body = {}) {
  const response = await fetch(API + "/" + method, {
    method: "POST",
    headers: { "content-type": "application/json" },
    body: JSON.stringify(body),
    signal: AbortSignal.timeout(65000)
  });
  const data = await response.json();
  if (!response.ok || !data.ok) {
    throw new Error(data.description || ("Telegram API " + response.status));
  }
  return data.result;
}

async function send(id, text, markup = menu()) {
  const chunks = [];
  for (let i = 0; i < text.length; i += 3900) chunks.push(text.slice(i, i + 3900));
  for (let i = 0; i < chunks.length; i++) {
    const body = { chat_id: id, text: chunks[i], disable_web_page_preview: true };
    if (i === 0 && markup) body.reply_markup = markup;
    await tg("sendMessage", body);
  }
}

async function copyTo(fromChat, messageId, toChat) {
  return tg("copyMessage", {
    chat_id: toChat,
    from_chat_id: fromChat,
    message_id: messageId
  });
}

function menu() {
  return {
    keyboard: [
      [{ text: "🎭 چت ناشناس" }, { text: "🏠 اتاق‌ها" }],
      [{ text: "➕ ساخت اتاق" }, { text: "⏭ نفر بعدی" }],
      [{ text: "🛑 پایان / خروج" }, { text: "🚩 گزارش" }],
      [{ text: "❔ راهنما" }]
    ],
    resize_keyboard: true,
    is_persistent: true
  };
}

function user(id) {
  const key = String(id);
  if (!store.users[key]) {
    store.users[key] = {
      mode: "idle",
      alias: "کاربر-" + key.slice(-4),
      blocked: [],
      aiHistory: [],
      aiDate: "",
      aiCount: 0
    };
  }
  return store.users[key];
}

function dateKey() {
  return new Intl.DateTimeFormat("en-CA", { timeZone: "Asia/Tehran" }).format(new Date());
}

function roomMembers(room) {
  return Array.isArray(room.members) ? room.members : [];
}

function cleanRoom(id) {
  const room = store.rooms[String(id)];
  if (!room) return;
  room.members = roomMembers(room).filter(uid => store.users[uid]?.mode === "room" && store.users[uid]?.roomId === String(id));
  if (room.members.length === 0) delete store.rooms[String(id)];
}

function rateAllowed(id) {
  const now = Date.now();
  const recent = (rate.get(String(id)) || []).filter(t => now - t < 10000);
  if (recent.length >= 8) {
    rate.set(String(id), recent);
    return false;
  }
  recent.push(now);
  rate.set(String(id), recent);
  return true;
}

async function endPair(id, notifyPeer = true) {
  const me = user(id);
  const peer = me.peer;
  me.mode = "idle";
  delete me.peer;
  if (peer && store.users[peer]) {
    const other = user(peer);
    if (other.peer === String(id)) {
      other.mode = "idle";
      delete other.peer;
      if (notifyPeer) await send(peer, "طرف مقابل گفت‌وگو را پایان داد.", menu());
    }
  }
  await saveStore();
}

async function matchRandom(id) {
  const me = user(id);
  if (me.mode === "chat") {
    await send(id, "اکنون در یک گفت‌وگو هستی. ابتدا آن را پایان بده.", menu());
    return;
  }
  if (me.mode === "room") {
    await send(id, "ابتدا با «پایان / خروج» از اتاق خارج شو.", menu());
    return;
  }
  if (me.mode === "waiting") {
    await send(id, "هنوز در صف انتظار هستی.", menu());
    return;
  }
  const candidates = Object.entries(store.users)
    .filter(([otherId, other]) =>
      otherId !== String(id) &&
      other.mode === "waiting" &&
      !(me.blocked || []).includes(otherId) &&
      !(other.blocked || []).includes(String(id))
    );
  if (!candidates.length) {
    me.mode = "waiting";
    await saveStore();
    await send(id, "در صف انتظار قرار گرفتی. به محض پیدا شدن نفر دیگر وصل می‌شوی.", menu());
    return;
  }
  const [peerId, peer] = candidates[Math.floor(Math.random() * candidates.length)];
  me.mode = "chat";
  me.peer = peerId;
  peer.mode = "chat";
  peer.peer = String(id);
  await saveStore();
  await send(peerId, "✅ یک نفر به تو متصل شد. گفت‌وگو را شروع کن.", menu());
  await send(id, "✅ متصل شدی. هویت تلگرامی شما برای طرف مقابل نمایش داده نمی‌شود.", menu());
}

async function listRooms(id) {
  const rooms = Object.values(store.rooms).filter(r => r.visibility === "public");
  if (!rooms.length) {
    await send(id, "فعلاً اتاق عمومی فعالی وجود ندارد. با «ساخت اتاق» یک اتاق بساز.", menu());
    return;
  }
  const lines = rooms.slice(0, 30).map(r =>
    "🏠 " + r.id + " | " + r.title + " | " + roomMembers(r).length + "/" + r.capacity + " عضو"
  );
  await send(id, "اتاق‌های عمومی:\\n\\n" + lines.join("\\n") + "\\n\\nبرای ورود: /joinroom شناسه", menu());
}

async function createRoom(id, args) {
  const me = user(id);
  if (me.mode !== "idle") {
    await send(id, "برای ساخت اتاق ابتدا از گفت‌وگو یا اتاق فعلی خارج شو.", menu());
    return;
  }
  const visibility = args[0] === "private" ? "private" : "public";
  const title = args.slice(1).join(" ").trim().slice(0, 40) || "اتاق گفت‌وگو";
  const roomId = String(store.nextRoomId++);
  const code = Math.random().toString(36).slice(2, 9).toUpperCase();
  store.rooms[roomId] = {
    id: roomId,
    title,
    visibility,
    code,
    owner: String(id),
    members: [String(id)],
    muted: [],
    banned: [],
    capacity: 30,
    createdAt: Date.now()
  };
  me.mode = "room";
  me.roomId = roomId;
  await saveStore();
  const invite = visibility === "private" ? "\\nکد دعوت خصوصی: " + code : "\\nشناسه اتاق: " + roomId;
  await send(id, "اتاق ساخته شد: " + title + invite + "\\nفرمان‌ها: /roominfo ، /leave ، /closeroom", menu());
}

async function joinRoom(id, roomIdOrCode) {
  const me = user(id);
  if (me.mode !== "idle") {
    await send(id, "برای ورود به اتاق ابتدا از گفت‌وگو یا اتاق فعلی خارج شو.", menu());
    return;
  }
  const room = Object.values(store.rooms).find(r =>
    (r.visibility === "public" && r.id === String(roomIdOrCode)) ||
    (r.visibility === "private" && r.code === String(roomIdOrCode).toUpperCase())
  );
  if (!room) {
    await send(id, "اتاق پیدا نشد یا کد دعوت اشتباه است.", menu());
    return;
  }
  if (room.banned.includes(String(id))) {
    await send(id, "دسترسی تو به این اتاق مسدود شده است.", menu());
    return;
  }
  if (roomMembers(room).length >= room.capacity) {
    await send(id, "ظرفیت این اتاق تکمیل است.", menu());
    return;
  }
  if (!roomMembers(room).includes(String(id))) room.members.push(String(id));
  me.mode = "room";
  me.roomId = room.id;
  await saveStore();
  await broadcastRoom(room, "➕ " + me.alias + " وارد اتاق شد.", String(id));
  await send(id, "به اتاق «" + room.title + "» وارد شدی. برای خروج /leave را بفرست.", menu());
}

async function broadcastRoom(room, text, exceptId = "") {
  const members = [...roomMembers(room)];
  for (const memberId of members) {
    if (memberId !== String(exceptId)) {
      try { await send(memberId, text, menu()); } catch (e) { console.error("Room notice:", e.message); }
    }
  }
}

async function leaveRoom(id) {
  const me = user(id);
  if (me.mode !== "room" || !me.roomId) {
    await send(id, "در اتاقی نیستی.", menu());
    return;
  }
  const room = store.rooms[me.roomId];
  const roomId = me.roomId;
  me.mode = "idle";
  delete me.roomId;
  if (room) {
    room.members = roomMembers(room).filter(x => x !== String(id));
    await broadcastRoom(room, "➖ " + me.alias + " از اتاق خارج شد.");
    if (room.owner === String(id) && room.members.length) room.owner = room.members[0];
    cleanRoom(roomId);
  }
  await saveStore();
  await send(id, "از اتاق خارج شدی.", menu());
}

async function closeRoom(id) {
  const me = user(id);
  if (me.mode !== "room" || !me.roomId) {
    await send(id, "در اتاقی نیستی.", menu());
    return;
  }
  const room = store.rooms[me.roomId];
  if (!room || room.owner !== String(id)) {
    await send(id, "فقط سازنده یا مدیر اتاق می‌تواند آن را ببندد.", menu());
    return;
  }
  for (const memberId of roomMembers(room)) {
    if (store.users[memberId]) {
      store.users[memberId].mode = "idle";
      delete store.users[memberId].roomId;
      if (memberId !== String(id)) await send(memberId, "اتاق توسط مدیر بسته شد.", menu());
    }
  }
  delete store.rooms[room.id];
  await saveStore();
  await send(id, "اتاق بسته شد.", menu());
}

async function roomInfo(id) {
  const me = user(id);
  const room = me.roomId && store.rooms[me.roomId];
  if (!room) {
    await send(id, "در اتاقی نیستی.", menu());
    return;
  }
  await send(id,
    "🏠 " + room.title +
    "\\nشناسه: " + room.id +
    "\\nاعضا: " + roomMembers(room).length + "/" + room.capacity +
    "\\nنقش تو: " + (room.owner === String(id) ? "مدیر اتاق" : "عضو") +
    (room.visibility === "private" && room.owner === String(id) ? "\\nکد دعوت: " + room.code : ""),
    menu()
  );
}

async function reportUser(id) {
  const me = user(id);
  if (me.mode !== "chat" || !me.peer) {
    await send(id, "برای گزارش باید در چت دونفره باشی.", menu());
    return;
  }
  const peer = me.peer;
  if (!me.blocked.includes(peer)) me.blocked.push(peer);
  await endPair(id, true);
  await saveStore();
  await send(id, "گزارش ثبت شد و این کاربر برای تو مسدود شد.", menu());
  if (ADMIN_ID) {
    try { await send(ADMIN_ID, "گزارش چت ناشناس ثبت شد. گزارش‌دهنده: " + id + " | شناسه کاربر گزارش‌شده: " + peer, null); }
    catch (e) { console.error("Report notification:", e.message); }
  }
}

async function gemini(id, prompt) {
  const me = user(id);
  const today = dateKey();
  if (me.aiDate !== today) {
    me.aiDate = today;
    me.aiCount = 0;
  }
  if (me.aiCount >= DAILY_LIMIT) {
    await send(id, "سهمیه روزانه دستیار هوش مصنوعی تمام شده است.", menu());
    return;
  }
  if (!GEMINI_KEY) {
    await send(id, "کلید هوش مصنوعی روی این سرور تنظیم نشده است. چت ناشناس و اتاق‌ها فعال‌اند.", menu());
    return;
  }
  const history = Array.isArray(me.aiHistory) ? me.aiHistory.slice(-6) : [];
  try {
    await tg("sendChatAction", { chat_id: id, action: "typing" });
    const response = await fetch(
      "https://generativelanguage.googleapis.com/v1beta/models/" + encodeURIComponent(GEMINI_MODEL) + ":generateContent",
      {
        method: "POST",
        headers: { "content-type": "application/json", "x-goog-api-key": GEMINI_KEY },
        body: JSON.stringify({
          systemInstruction: { parts: [{ text: "تو BENTECH هستی؛ یک دستیار هوش مصنوعی فارسی‌زبان. طبیعی، دقیق و محترمانه پاسخ بده. خودت را انسان واقعی معرفی نکن. اگر پاسخ را نمی‌دانی، صادقانه بگو." }] },
          contents: [...history, { role: "user", parts: [{ text: prompt }] }],
          generationConfig: { temperature: 0.7, maxOutputTokens: 700 }
        }),
        signal: AbortSignal.timeout(30000)
      }
    );
    const data = await response.json();
    if (!response.ok) throw new Error(data?.error?.message || ("Gemini HTTP " + response.status));
    const answer = (data?.candidates?.[0]?.content?.parts || []).map(p => p.text || "").join("").trim();
    if (!answer) throw new Error("Empty Gemini response");
    me.aiHistory = [...history, { role: "user", parts: [{ text: prompt }] }, { role: "model", parts: [{ text: answer }] }].slice(-6);
    me.aiCount += 1;
    await saveStore();
    await send(id, answer, menu());
  } catch (e) {
    console.error("Gemini:", e.message);
    await send(id, "هوش مصنوعی فعلاً پاسخگو نیست یا سهمیه API آن تمام شده است. امکانات چت و اتاق‌ها مستقل‌اند.", menu());
  }
}

async function handleMessage(message) {
  const id = String(message.chat?.id || "");
  if (!id || message.chat?.type !== "private") return;
  const me = user(id);
  if (!rateAllowed(id)) {
    await send(id, "برای جلوگیری از اسپم، کمی آهسته‌تر پیام بده.", menu());
    return;
  }

  const text = (message.text || message.caption || "").trim();
  const command = text.split(/\\s+/)[0].toLowerCase();
  const args = text.split(/\\s+/).slice(1);

  if (command === "/start") {
    await send(id,
      "سلام! به BENTECH خوش آمدی.\\n\\nچت ناشناس، اتاق‌های عمومی و خصوصی و دستیار هوش مصنوعی مدیر در دسترس‌اند.\\n\\nبرای حفظ امنیت، شماره تلفن، نشانی، نام مدرسه یا اطلاعات شخصی را در گفت‌وگوها منتشر نکن. در صورت مزاحمت گزارش بده.",
      menu()
    );
    return;
  }
  if (command === "/help" || text === "❔ راهنما") {
    await send(id,
      "🎭 /anon — چت ناشناس تصادفی\\n⏭ /next — نفر بعدی\\n🛑 /stop — پایان چت یا خروج از صف\\n🚩 /report — گزارش و مسدودسازی طرف مقابل\\n\\n🏠 /rooms — فهرست اتاق‌های عمومی\\n➕ /create public عنوان — ساخت اتاق عمومی\\n🔒 /create private عنوان — ساخت اتاق خصوصی\\n/joinroom شناسه — ورود به اتاق عمومی\\n/join کد — ورود با کد دعوت\\n/roominfo — اطلاعات اتاق\\n/leave — خروج از اتاق\\n/closeroom — بستن اتاق توسط سازنده\\n\\nمدیر ربات می‌تواند با ربات درباره موضوعات مختلف صحبت کند.",
      menu()
    );
    return;
  }

  if (["/anon", "/search"].includes(command) || text === "🎭 چت ناشناس") {
    await matchRandom(id);
    return;
  }
  if (command === "/next" || text === "⏭ نفر بعدی") {
    if (me.mode === "chat") await endPair(id, true);
    else if (me.mode === "waiting") { me.mode = "idle"; await saveStore(); }
    await matchRandom(id);
    return;
  }
  if (command === "/stop" || text === "🛑 پایان / خروج") {
    if (me.mode === "chat") await endPair(id, true);
    else if (me.mode === "waiting") { me.mode = "idle"; await saveStore(); await send(id, "از صف انتظار خارج شدی.", menu()); }
    else if (me.mode === "room") await leaveRoom(id);
    else await send(id, "در حال حاضر در چت یا اتاقی نیستی.", menu());
    return;
  }
  if (command === "/report" || text === "🚩 گزارش") {
    await reportUser(id);
    return;
  }
  if (command === "/rooms" || text === "🏠 اتاق‌ها") {
    await listRooms(id);
    return;
  }
  if (command === "/create" || text === "➕ ساخت اتاق") {
    await createRoom(id, args.length ? args : ["public", "اتاق گفت‌وگو"]);
    return;
  }
  if (command === "/joinroom") {
    await joinRoom(id, args[0] || "");
    return;
  }
  if (command === "/join") {
    await joinRoom(id, args[0] || "");
    return;
  }
  if (command === "/roominfo") {
    await roomInfo(id);
    return;
  }
  if (command === "/leave") {
    await leaveRoom(id);
    return;
  }
  if (command === "/closeroom") {
    await closeRoom(id);
    return;
  }
  if (command === "/stats" && id === ADMIN_ID) {
    const active = Object.values(store.users).filter(u => u.mode === "chat").length / 2;
    const waiting = Object.values(store.users).filter(u => u.mode === "waiting").length;
    await send(id, "کاربران ثبت‌شده: " + Object.keys(store.users).length + "\\nچت‌های فعال: " + active + "\\nمنتظر: " + waiting + "\\nاتاق‌ها: " + Object.keys(store.rooms).length, menu());
    return;
  }

  if (me.mode === "chat" && me.peer) {
    try {
      await copyTo(id, message.message_id, me.peer);
    } catch (e) {
      console.error("Anonymous copy error:", e.message);
      await send(id, "ارسال پیام انجام نشد. ممکن است نوع این پیام پشتیبانی نشود.", menu());
    }
    return;
  }

  if (me.mode === "room" && me.roomId) {
    const room = store.rooms[me.roomId];
    if (!room || room.muted.includes(id)) {
      await send(id, "امکان ارسال پیام در این اتاق وجود ندارد.", menu());
      return;
    }
    for (const memberId of roomMembers(room)) {
      if (memberId !== id) {
        try { await copyTo(id, message.message_id, memberId); }
        catch (e) { console.error("Room copy error:", e.message); }
      }
    }
    return;
  }

  if (id === ADMIN_ID && message.text && !message.text.startsWith("/")) {
    await gemini(id, message.text);
    return;
  }

  await send(id, "برای شروع، چت ناشناس یا اتاق‌ها را انتخاب کن. برای راهنما /help را بفرست.", menu());
}

async function main() {
  await loadStore();
  console.log("BENTECH standalone bot starting...");
  // Long polling and webhook delivery cannot run simultaneously for the same bot.
  await tg("deleteWebhook", { drop_pending_updates: false });
  console.log("Telegram webhook removed; long polling is active.");
  while (true) {
    try {
      const updates = await tg("getUpdates", {
        offset,
        timeout: 50,
        allowed_updates: ["message"]
      });
      for (const update of updates) {
        offset = update.update_id + 1;
        try {
          if (update.message) await handleMessage(update.message);
        } catch (e) {
          console.error("Update handler error:", e.message);
        }
      }
    } catch (e) {
      console.error("Polling error:", e.message);
      await new Promise(resolve => setTimeout(resolve, 3000));
    }
  }
}

process.on("SIGINT", () => {
  console.log("Stopping...");
  process.exit(0);
});
process.on("SIGTERM", () => process.exit(0));

main().catch(e => {
  console.error("Fatal error:", e);
  process.exit(1);
});