//#region src/core/routingTags.ts
var e = "tags", t = 1024, n = (e) => {
	let t = typeof e == "string" ? e : "";
	if (t.length > 1024) throw Error("Invalid routing tags");
	let n = /* @__PURE__ */ new Set();
	for (let e of t.split(",")) {
		let t = e.trim();
		if (t && (!/^[A-Za-z0-9_-]{1,64}$/.test(t) || (n.add(t), n.size > 10))) throw Error("Invalid routing tags");
	}
	let r = Array.from(n);
	if (r.reduce((e, t) => e + t.length, 0) > 640) throw Error("Invalid routing tags");
	return r;
};
//#endregion
export { t as ROUTING_TAGS_MAX_INPUT_LENGTH, e as ROUTING_TAGS_URL_PARAM, n as normalizeRoutingTags };
