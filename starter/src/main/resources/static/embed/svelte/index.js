import { messages as e } from "../locales/index/index.js";
import t from "../utils/logger/index.js";
import n from "../index/index.js";
import { onDestroy as r, onMount as i } from "svelte";
import { addMessages as a, getLocaleFromNavigator as o, init as s } from "svelte-i18n";
Object.entries(e).forEach(([e, t]) => {
	a(e, t);
}), s({
	fallbackLocale: "en",
	initialLocale: o()
});
var c = (e) => typeof e == "string" || e instanceof HTMLElement ? e : null, l = null, u = 0, d = "floating", f = null, p = void 0, m = void 0, h = (e, t) => e === "inline" && t?.mode !== "fixed-right", g = (e, a) => {
	t.debug("config", a, e);
	let s = (t) => {
		let r = m ?? t.mode, i = {
			...h(r, t.inlineConfig) ? {
				...t,
				mode: r,
				container: t.container || e
			} : {
				...t,
				mode: r
			},
			locale: t.locale || o() || "zh-cn",
			onToggleViewMode: (e) => {
				m = e, d = e, t.onToggleViewMode?.(e);
			}
		}, a = i.mode || "floating", s = c(i.container);
		l && (h(d, p) !== h(a, t.inlineConfig) || h(a, t.inlineConfig) && f !== s) && (l.destroy(), l = null, delete window.bytedesk), d = a, f = s, p = t.inlineConfig, l ? (window.bytedesk = l, l.setConfig(i, {
			replaceChatConfig: !0,
			replaceTabsConfig: !0
		})) : (l = new n(i), window.bytedesk = l, l.init());
	};
	return i(() => {
		u++, s(a);
	}), r(() => {
		u--, u <= 0 && setTimeout(() => {
			l && u <= 0 && (l.destroy(), l = null, d = "floating", f = null, p = void 0, m = void 0, delete window.bytedesk, u = 0);
		}, 100);
	}), {
		update(e) {
			s(e);
		},
		destroy() {}
	};
};
//#endregion
export { g as BytedeskSvelte };
