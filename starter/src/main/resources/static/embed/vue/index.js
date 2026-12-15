import { messages as e } from "../locales/index/index.js";
import t from "../index/index.js";
import { defineComponent as n, h as r, onMounted as i, onUnmounted as a, ref as o, watch as s } from "vue";
import { createI18n as c } from "vue-i18n";
//#region src/adapters/vue.ts
var l = c({
	locale: "zh-cn",
	messages: e
}), u = (e) => typeof e == "string" || e instanceof HTMLElement ? e : null, d = null, f = 0, p = "floating", m = null, h = void 0, g = void 0, _ = (e, t) => e === "inline" && t?.mode !== "fixed-right", v = n({
	name: "BytedeskVue",
	props: { locale: {
		type: String,
		default: "zh-cn"
	} },
	emits: ["init"],
	setup(e, { attrs: n, emit: c }) {
		let v = null, y = o(null), b = () => ({
			...n,
			locale: e.locale
		}), x = (e) => {
			let t = g ?? e.mode;
			return {
				..._(t, e.inlineConfig) ? {
					...e,
					mode: t,
					container: e.container || y.value || void 0
				} : {
					...e,
					mode: t
				},
				onToggleViewMode: (t) => {
					g = t, p = t, e.onToggleViewMode?.(t);
				}
			};
		}, S = (e) => {
			let n = x(e), r = n.mode || "floating", i = u(n.container);
			d && (_(p, h) !== _(r, e.inlineConfig) || _(r, e.inlineConfig) && m !== i) && (d.destroy(), d = null, delete window.bytedesk), d ? (p = r, m = i, h = e.inlineConfig, v = d, window.bytedesk = d, d.setConfig(n, {
				replaceChatConfig: !0,
				replaceTabsConfig: !0
			}), c("init", v)) : (d = new t(n), p = r, m = i, h = e.inlineConfig, v = d, window.bytedesk = d, d.init(), c("init", v));
		};
		return i(() => {
			f++, l.global.locale = e.locale, S(b());
		}), s(() => ({
			...n,
			locale: e.locale
		}), () => {
			d && S(b());
		}, { deep: !0 }), a(() => {
			f--, v = null, f <= 0 && setTimeout(() => {
				d && f <= 0 && (d.destroy(), d = null, p = "floating", m = null, h = void 0, g = void 0, delete window.bytedesk, f = 0);
			}, 100);
		}), () => {
			let e = b();
			return _(g ?? e.mode, e.inlineConfig) ? r("div", {
				ref: y,
				style: {
					width: "100%",
					height: "100%",
					minHeight: "400px",
					position: "relative",
					overflow: "hidden"
				}
			}) : r("div", { style: { display: "none" } });
		};
	}
});
//#endregion
export { v as BytedeskVue };
