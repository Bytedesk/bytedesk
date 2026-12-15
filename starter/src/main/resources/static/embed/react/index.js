import { messages as e } from "../locales/index/index.js";
import t from "../index/index.js";
import { useEffect as n, useRef as r } from "react";
import { IntlProvider as i } from "react-intl";
import { jsx as a } from "react/jsx-runtime";
//#region src/adapters/react.tsx
var o = (e) => typeof e == "string" || e instanceof HTMLElement ? e : null, s = (e) => Array.isArray(e) ? e.map(s) : typeof e == "function" ? e.toString() : e && typeof e == "object" ? Object.keys(e).sort().reduce((t, n) => (t[n] = s(e[n]), t), {}) : e, c = (e) => JSON.stringify(s(e)), l = ({ locale: t = "zh-cn", ...n }) => /* @__PURE__ */ a(i, {
	messages: e[t],
	locale: t,
	defaultLocale: "zh-cn",
	children: /* @__PURE__ */ a(_, {
		...n,
		locale: t
	})
}), u = null, d = 0, f = "floating", p = null, m = void 0, h = void 0, g = (e, t) => e === "inline" && t?.mode !== "fixed-right", _ = (e) => {
	let i = r(null), s = r(null), l = r(!1), { onInit: _, ...v } = e, y = c(v);
	return n(() => {
		let e = h ?? v.mode, n = g(e, v.inlineConfig), r = {
			...v,
			mode: e,
			...n ? { container: v.container || s.current || void 0 } : {},
			onToggleViewMode: (e) => {
				h = e, f = e, v.onToggleViewMode?.(e);
			}
		}, a = r.mode || "floating", c = o(r.container), y = !!u && (g(f, m) !== g(a, v.inlineConfig) || g(a, v.inlineConfig) && p !== c);
		return d++, y && (u.destroy(), u = null, delete window.bytedesk), u ? (f = a, p = c, m = v.inlineConfig, i.current = u, window.bytedesk = u, u.setConfig(r, {
			replaceChatConfig: !0,
			replaceTabsConfig: !0
		}), l.current || (l.current = !0, _?.())) : (u = new t(r), f = a, p = c, m = v.inlineConfig, i.current = u, window.bytedesk = u, u.init().then(() => {
			l.current = !0, _?.();
		}).catch((e) => {
			console.error("BytedeskWeb 初始化失败:", e), l.current = !0, _?.();
		})), () => {
			d--, i.current = null, d <= 0 && setTimeout(() => {
				u && d <= 0 && (u.destroy(), u = null, f = "floating", p = null, m = void 0, h = void 0, delete window.bytedesk, d = 0);
			}, 100);
		};
	}, [y]), (h ?? v.mode) === "inline" && v.inlineConfig?.mode !== "fixed-right" ? /* @__PURE__ */ a("div", {
		ref: s,
		style: {
			width: "100%",
			height: "100%",
			minHeight: "400px",
			position: "relative",
			overflow: "hidden"
		}
	}) : null;
};
//#endregion
export { l as BytedeskReact };
