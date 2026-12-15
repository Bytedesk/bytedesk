import e from "../../utils/logger/index.js";
//#region src/core/embedDomainPolicy.ts
function t(e) {
	let t = e.chatConfig, n = String(t?.t ?? "").trim().toUpperCase();
	return (/* @__PURE__ */ "3.4.6.7.8.9.10.11.12.13.14.15.16.17.18.19.20.MEMBER.GROUP.FEEDBACK.ASSISTANT.CHANNEL.LOCAL.FRIEND.TICKET_INTERNAL.KBASE.KBDOC.LLM.UNIFIED.HISTORY.WORKFLOW.QUEUE.CALLCENTER.TICKET_EXTERNAL".split(".")).includes(n) || !t?.sid ? null : JSON.stringify([
		e.apiUrl || "https://api.weiyuai.cn",
		n,
		t.sid,
		t.debug === !0,
		t.draft === !0,
		t.settingsUid || ""
	]);
}
function n(e, t) {
	let n = e.toLowerCase().replace(/\.$/, "");
	return t.split(/[\n,;]+/).some((e) => {
		let t = e.trim().toLowerCase().replace(/\.$/, ""), r = t.startsWith("*."), i = r ? t.slice(2) : t;
		return !i || i.length > 253 || !i.split(".").every((e) => /^[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?$/.test(e)) ? !1 : r ? n.endsWith(`.${i}`) && n.length > i.length + 1 : n === i;
	});
}
async function r(r, i) {
	if (!t(r)) return !0;
	let a = r.chatConfig, o = (r.apiUrl || "https://api.weiyuai.cn").replace(/\/+$/, ""), s = new URL(`${o}/visitor/api/v1/embed-settings`, window.location.href);
	s.searchParams.set("type", a.t), s.searchParams.set("sid", a.sid), a.debug && s.searchParams.set("debug", "true"), a.draft && s.searchParams.set("draft", "true"), a.settingsUid && s.searchParams.set("settingsUid", a.settingsUid);
	let c = await fetch(s.toString());
	if (!c.ok && c.status !== 404) throw Error(`Embed settings request failed: ${c.status}`);
	let l = await c.json();
	if (l && typeof l == "object" && "code" in l && l.code === 404 && "message" in l && typeof l.message == "string" && /^No static resource visitor\/api\/v1\/embed-settings(?:[ .]|$)/.test(l.message)) return e.warn("服务端尚未提供 embed-settings 接口，嵌入域名白名单按默认关闭处理；启用前请升级服务端"), !0;
	if (!c.ok) throw Error(`Embed settings request failed: ${c.status}`);
	if (l && typeof l == "object" && "code" in l) {
		if (l.code !== 200 || !("data" in l)) throw Error("Invalid embed settings response");
		l = l.data;
	}
	if (!l || typeof l != "object" || Array.isArray(l)) throw Error("Invalid embed settings response");
	let u = "enabled" in l ? l.enabled : void 0;
	if (u === !1 || u == null) return !0;
	if (u !== !0 || !("domains" in l) || l.domains !== null && typeof l.domains != "string") throw Error("Invalid embed settings response");
	return n(i, l.domains || "");
}
//#endregion
export { r as checkEmbedPolicy, t as embedPolicyKey, n as matchesEmbedDomain };
