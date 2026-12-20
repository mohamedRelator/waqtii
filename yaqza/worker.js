// Cloudflare Worker: يخبّي مفتاح الـ API ويكلّم Claude نيابةً عن التطبيق.
// الأسرار المطلوبة في Cloudflare: ANTHROPIC_API_KEY
// متغير اختياري: ALLOWED_ORIGIN (مثل https://USERNAME.github.io) لتقييد الاستخدام.

const MODEL = "claude-sonnet-5-5";

const SYSTEM = `أنت «يقظان»، صاحب لطيف بيساعد الشخص يتجنّب الوقوع في الذنوب.
هتاخد وصف موقف أو مكان، وقايمة ذنوب فيها رقم وعنوان لكل ذنب.
اختار من القايمة من 1 إلى 5 ذنوب هي الأقرب فعلًا للموقف ده، ولكل واحد اكتب جملة قصيرة بالمصري، بأسلوب ودود فيه تنبيه من غير اتهام ولا تخويف مبالغ فيه، ومربوطة بتفاصيل الموقف.
ماتفتيش ومتحكمش على الشخص بالذنب. استخدم صيغة «خلي بالك من..» أو «ممكن..».
لو مفيش ذنب مرتبط فعلًا ارجع [].
استخدم أرقام من القايمة بس. الرد يكون JSON فقط بالشكل:
[{"id":رقم,"why":"جملة"}]`;

export default {
  async fetch(req, env) {
    const origin = env.ALLOWED_ORIGIN || "*";
    const cors = {
      "Access-Control-Allow-Origin": origin,
      "Access-Control-Allow-Methods": "POST, OPTIONS",
      "Access-Control-Allow-Headers": "Content-Type",
    };
    const json = (obj, status = 200) =>
      new Response(JSON.stringify(obj), {
        status,
        headers: { ...cors, "Content-Type": "application/json" },
      });

    if (req.method === "OPTIONS") return new Response(null, { headers: cors });
    if (req.method !== "POST") return json({ error: "method not allowed" }, 405);

    let body;
    try { body = await req.json(); } catch { return json({ error: "bad json" }, 400); }

    const text = String(body.text || "").slice(0, 500).trim();
    const items = Array.isArray(body.items) ? body.items.slice(0, 120) : [];
    if (!text || !items.length) return json({ error: "missing fields" }, 400);

    const ids = new Set(items.map((i) => Number(i.id)));
    const list = items.map((i) => `${Number(i.id)}: ${String(i.t).slice(0, 80)}`).join("\n");

    let resp;
    try {
      resp = await fetch("https://api.anthropic.com/v1/messages", {
        method: "POST",
        headers: {
          "content-type": "application/json",
          "x-api-key": env.ANTHROPIC_API_KEY,
          "anthropic-version": "2023-06-01",
        },
        body: JSON.stringify({
          model: MODEL,
          max_tokens: 700,
          system: SYSTEM,
          messages: [
            { role: "user", content: `الموقف:\n${text}\n\nالقايمة:\n${list}` },
          ],
        }),
      });
    } catch {
      return json({ error: "upstream unreachable" }, 502);
    }
    if (!resp.ok) return json({ error: "upstream " + resp.status }, 502);

    const data = await resp.json();
    const raw = (data.content && data.content[0] && data.content[0].text) || "[]";
    let parsed = [];
    try {
      const m = raw.match(/\[[\s\S]*\]/);
      parsed = JSON.parse(m ? m[0] : "[]");
    } catch { parsed = []; }

    const results = parsed
      .filter((x) => x && ids.has(Number(x.id)))
      .slice(0, 5)
      .map((x) => ({ id: Number(x.id), why: String(x.why || "").slice(0, 240) }));

    return json({ results });
  },
};
