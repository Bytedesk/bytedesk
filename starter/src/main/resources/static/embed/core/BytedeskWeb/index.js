import { BYTEDESK_BROWSE_FAILED_TIMESTAMP as e, BYTEDESK_BROWSE_LAST_TIMESTAMP as t, BYTEDESK_UID as n, BYTEDESK_VISITOR_UID as r, POST_MESSAGE_AUTO_SEND_TEXT as i, POST_MESSAGE_CENTER_MAXIMIZE_CHANGED as a, POST_MESSAGE_CLOSE_CHAT_WINDOW as o, POST_MESSAGE_HISTORY_BUTTON_SYNC as s, POST_MESSAGE_INVITE_VISITOR as c, POST_MESSAGE_INVITE_VISITOR_ACCEPT as l, POST_MESSAGE_INVITE_VISITOR_REJECT as u, POST_MESSAGE_LOCALSTORAGE_RESPONSE as d, POST_MESSAGE_MAXIMIZE_WINDOW as f, POST_MESSAGE_MESSAGE_BUBBLE_CLICK as p, POST_MESSAGE_MINIMIZE_WINDOW as m, POST_MESSAGE_RECEIVE_MESSAGE as h, POST_MESSAGE_RESET_ANONYMOUS_VISITOR as g, POST_MESSAGE_TOGGLE_CENTER_MAXIMIZE as _, POST_MESSAGE_TOGGLE_VIEW_MODE as v, POST_MESSAGE_VIEW_MODE_CHANGED as y, POST_MESSAGE_WINDOW_CONTROLS_SYNC as b, POST_MESSAGE_WINDOW_DRAG_END as x, POST_MESSAGE_WINDOW_DRAG_MOVE as S, POST_MESSAGE_WINDOW_DRAG_START as C, URL_PARAM_CENTER_MAXIMIZE_BUTTON as w, URL_PARAM_CLOSE_BUTTON as T, URL_PARAM_HISTORY_BUTTON as E, URL_PARAM_MAXIMIZE_BUTTON as D, URL_PARAM_MINIMIZE_BUTTON as O, URL_PARAM_TOGGLE_VIEW_MODE_BUTTON as k, URL_PARAM_VIEW_MODE as A } from "../../utils/constants/index.js";
import { logBizMessageCallbackDebug as j } from "../../utils/bizMessageCallbackDebug/index.js";
import { getLocaleMessages as M } from "../../locales/index/index.js";
import N, { setGlobalConfig as P } from "../../utils/logger/index.js";
import { serializeBrowseConfig as F } from "../browseUrl/index.js";
import { ROUTING_TAGS_URL_PARAM as I, normalizeRoutingTags as L } from "../routingTags/index.js";
import { checkEmbedPolicy as R, embedPolicyKey as z } from "../embedDomainPolicy/index.js";
//#region src/core/BytedeskWeb.ts
var B = class {
	config;
	originalBodyPaddingRight = null;
	resizeHandler = null;
	resizeDebounceTimer = null;
	resizeObserver = null;
	messageHandler = null;
	windowTransitionHandler = null;
	unreadBadgeMode = "hidden";
	unreadBadgeCount = 0;
	bubble = null;
	bubbleContainer = null;
	minimizedBar = null;
	buttonElements = [];
	buttonPreviewElement = null;
	buttonPreviewHideTimer = null;
	window = null;
	centerMaximizeOverlay = null;
	centerMaximizeRestoreStyle = null;
	centerMaximizeAnimation = null;
	embedNavBar = null;
	isEmbedMode = !1;
	embedCurrentUrl = "";
	inviteDialog = null;
	contextMenu = null;
	hideTimeout = null;
	isVisible = !1;
	isDragging = !1;
	isMinimizedBarDragging = !1;
	dragDidMove = !1;
	windowState = "normal";
	loopCount = 0;
	loopTimer = null;
	isDestroyed = !1;
	allowedEmbedPolicyKey;
	embedPolicyRevision = 0;
	pendingEmbedPolicyKey;
	embedInitStarted = !1;
	embedInitFinished = !1;
	isWindowDragging = !1;
	windowDragState = null;
	initVisitorPromise = null;
	getUnreadMessageCountPromise = null;
	clearUnreadMessagesPromise = null;
	feedbackTooltip = null;
	feedbackDialog = null;
	selectedText = "";
	selectionDebounceTimer = null;
	isTooltipVisible = !1;
	lastSelectionText = "";
	lastMouseEvent = null;
	lastSelectionRect = null;
	bubbleMessages = [];
	bubbleMessageIndex = 0;
	bubbleMessageTimer = null;
	bubbleMessageTransitionTimer = null;
	bubbleMessageViewportElement = null;
	bubbleMessageContentElement = null;
	bubblePendingMessageElement = null;
	bubbleTickerTrackElement = null;
	bubbleTickerStyleElement = null;
	bubbleIconElement = null;
	bubbleTitleElement = null;
	bubbleSubtitleElement = null;
	constructor(e) {
		this.config = {
			...this.getDefaultConfig(),
			...e
		}, P(this.config), this.setupApiUrl();
	}
	async setupApiUrl() {
		try {
			let { setApiUrl: e } = await import("../../apis/request/index.js"), t = this.config.apiUrl || "https://api.weiyuai.cn";
			e(t), N.info("API URL 已设置为:", t);
		} catch (e) {
			N.error("设置API URL时出错:", e);
		}
	}
	async authorizeEmbed(e) {
		try {
			let t = await R(e, window.location.hostname);
			return t || N.error(`访客组件未显示：宿主域名 ${window.location.hostname} 不在嵌入域名白名单中`), t;
		} catch (e) {
			return N.error("访客组件未显示：无法验证嵌入域名白名单", e), !1;
		}
	}
	mergeConfig(e, t) {
		let n = !!(t?.replaceChatConfig && e.chatConfig), r = t?.replaceTabsConfig ? this.getDefaultTabsConfig() : this.config.tabsConfig || {};
		return {
			...this.config,
			...e,
			inviteConfig: {
				...this.config.inviteConfig || {},
				...e.inviteConfig || {}
			},
			tabsConfig: {
				...r,
				...e.tabsConfig || {}
			},
			bubbleConfig: {
				...this.config.bubbleConfig || {},
				...e.bubbleConfig || {}
			},
			buttonConfig: {
				...this.config.buttonConfig || {},
				...e.buttonConfig || {}
			},
			feedbackConfig: {
				...this.config.feedbackConfig || {},
				...e.feedbackConfig || {}
			},
			chatConfig: n ? e.chatConfig : e.chatConfig ? {
				...this.config.chatConfig || {},
				...e.chatConfig
			} : this.config.chatConfig,
			browseConfig: {
				...this.config.browseConfig || {},
				...e.browseConfig || {}
			},
			animation: {
				...this.config.animation || {},
				...e.animation || {}
			},
			window: {
				...this.config.window || {},
				...e.window || {}
			},
			minimizedBarConfig: {
				...this.config.minimizedBarConfig || {},
				...e.minimizedBarConfig || {}
			},
			theme: {
				...this.config.theme || {},
				...e.theme || {}
			},
			buttonsConfig: e.buttonsConfig ?? this.config.buttonsConfig
		};
	}
	isInlineMode() {
		return this.config.mode === "inline";
	}
	isInlineFixedRightMode() {
		return this.isInlineMode() && this.config.inlineConfig?.mode === "fixed-right";
	}
	getInlineFixedRightWidth() {
		return this.config.inlineConfig?.width || this.config.window?.width || 420;
	}
	getInlineFixedRightTopOffset() {
		return this.config.inlineConfig?.offsetTop || 0;
	}
	getInlineFixedRightBottomOffset() {
		return this.config.inlineConfig?.offsetBottom || 0;
	}
	applyInlineFixedRightBodySpacing() {
		this.isInlineFixedRightMode() && (this.originalBodyPaddingRight === null && (this.originalBodyPaddingRight = document.body.style.paddingRight || ""), document.body.style.paddingRight = `${this.getInlineFixedRightWidth()}px`);
	}
	restoreInlineFixedRightBodySpacing() {
		this.originalBodyPaddingRight !== null && (document.body.style.paddingRight = this.originalBodyPaddingRight, this.originalBodyPaddingRight = null);
	}
	isFloatingMode() {
		return !this.config.mode || this.config.mode === "floating";
	}
	resolveContainer() {
		if (!this.isInlineMode() || this.isInlineFixedRightMode()) return document.body;
		let e = this.config.container;
		return typeof e == "string" ? document.querySelector(e) : e instanceof HTMLElement ? e : null;
	}
	getWindowParent() {
		return this.isInlineMode() ? this.resolveContainer() : document.body;
	}
	isElementAttached(e) {
		return e ? this.isInlineMode() ? !!e.parentElement : document.body.contains(e) : !1;
	}
	detachElement(e) {
		e?.parentElement && e.parentElement.removeChild(e);
	}
	detachChatWindowForRebuild() {
		this.exitCenterMaximizeForTeardown(), this.detachElement(this.window), this.window = null;
	}
	clearResizeSubscriptions() {
		this.resizeHandler &&= (window.removeEventListener("resize", this.resizeHandler), null), this.resizeDebounceTimer !== null && (window.clearTimeout(this.resizeDebounceTimer), this.resizeDebounceTimer = null), this.resizeObserver &&= (this.resizeObserver.disconnect(), null);
	}
	refreshFloatingUi() {
		if (!this.isFloatingMode()) return;
		let e = !!(this.inviteDialog && document.body.contains(this.inviteDialog) && this.inviteDialog.style.display !== "none");
		this.stopBubbleMessageRotation(), this.stopBubbleMessageTransition(), this.destroyBubbleTicker(), this.hideButtonPreview(), this.bubbleContainer && document.body.contains(this.bubbleContainer) && this.bubbleContainer.remove(), this.bubbleContainer = null, this.bubble = null, this.buttonElements = [], this.bubbleMessageViewportElement = null, this.bubbleMessageContentElement = null, this.bubblePendingMessageElement = null, this.bubbleTickerTrackElement = null, this.bubbleTickerStyleElement = null, this.bubbleIconElement = null, this.bubbleTitleElement = null, this.bubbleSubtitleElement = null, this.bubbleMessages = [], this.bubbleMessageIndex = 0, this.inviteDialog && document.body.contains(this.inviteDialog) && this.inviteDialog.remove(), this.inviteDialog = null, this.createBubble(), this.createInviteDialog(), this.windowState === "minimized" && (this.hideDefaultFloatingUi(), this.showMinimizedBar()), e && this.showInviteDialog();
	}
	getMinimizedBarLabel() {
		return this.config.minimizedBarConfig?.text?.trim() || M(this.config.locale).actions.continueChat;
	}
	createMinimizedBarIcon() {
		let e = document.createElement("span");
		return e.textContent = "💬", e.setAttribute("aria-hidden", "true"), e.style.cssText = "\n      display: inline-flex;\n      align-items: center;\n      justify-content: center;\n      font-size: 16px;\n      line-height: 1;\n      flex-shrink: 0;\n    ", e;
	}
	createMinimizedBarLabelElement(e) {
		let t = document.createElement("span");
		return t.textContent = e, t.style.cssText = "\n      display: inline-flex;\n      align-items: center;\n      min-width: 0;\n      overflow: hidden;\n      text-overflow: ellipsis;\n      white-space: nowrap;\n    ", t;
	}
	hideDefaultFloatingUi() {
		this.bubbleContainer && (this.bubbleContainer.style.display = "none"), this.hideInviteDialog(), this.hideButtonPreview();
	}
	restoreDefaultFloatingUi() {
		this.bubbleContainer && (this.bubbleContainer.style.display = "block"), this.bubble && (this.bubble.style.display = "flex");
	}
	removeMinimizedBar() {
		this.minimizedBar && document.body.contains(this.minimizedBar) && this.minimizedBar.remove(), this.minimizedBar = null;
	}
	showMinimizedBar() {
		this.removeMinimizedBar();
		let e = document.createElement("button"), t = this.getMinimizedBarLabel(), n = window.innerWidth <= 768, r = this.config.theme?.textColor || "#ffffff", i = this.config.theme?.backgroundColor || "#0066FF", a = this.config.draggable !== !1;
		if (e.type = "button", e.setAttribute("aria-label", t), e.style.cssText = n ? `
        position: fixed;
        left: 0;
        right: 0;
        bottom: 0;
        height: 52px;
        padding: 0 20px;
        border: none;
        border-top: 1px solid rgba(255, 255, 255, 0.18);
        background: ${i};
        color: ${r};
        display: flex;
        align-items: center;
        justify-content: center;
        gap: 8px;
        font-size: 15px;
        font-weight: 600;
        letter-spacing: 0.02em;
        cursor: pointer;
        z-index: 10001;
        box-shadow: 0 -8px 24px rgba(15, 23, 42, 0.18);
      ` : `
        position: fixed;
        ${this.config.placement === "bottom-right" ? "right" : "left"}: ${this.config.marginSide}px;
        bottom: 0;
        min-width: 164px;
        max-width: min(320px, calc(100vw - 32px));
        height: 46px;
        padding: 0 20px;
        border: none;
        border-radius: 12px 12px 0 0;
        background: ${i};
        color: ${r};
        display: inline-flex;
        align-items: center;
        justify-content: center;
        gap: 8px;
        font-size: 14px;
        font-weight: 600;
        letter-spacing: 0.02em;
        cursor: ${a ? "grab" : "pointer"};
        z-index: 10001;
        box-shadow: 0 -8px 24px rgba(15, 23, 42, 0.18);
      `, e.appendChild(this.createMinimizedBarIcon()), e.appendChild(this.createMinimizedBarLabelElement(t)), a && !n) {
			let t = 0, n = 0, r = 0, i = 0, a = !1;
			e.addEventListener("mousedown", (o) => {
				if (o.button !== 0) return;
				this.isMinimizedBarDragging = !0, t = o.clientX, n = o.clientY, a = !1;
				let s = e.getBoundingClientRect();
				r = s.left, i = window.innerHeight - s.bottom, e.style.transition = "none", e.style.cursor = "grabbing";
			}), document.addEventListener("mousemove", (o) => {
				if (!this.isMinimizedBarDragging) return;
				o.preventDefault();
				let s = o.clientX - t, c = o.clientY - n;
				(Math.abs(s) > 5 || Math.abs(c) > 5) && (a = !0);
				let l = e.offsetWidth, u = r + s, d = Math.max(0, i - c);
				if (u + l / 2 <= window.innerWidth / 2) e.style.left = `${Math.max(0, u)}px`, e.style.right = "auto";
				else {
					let t = window.innerWidth - u - l;
					e.style.right = `${Math.max(0, t)}px`, e.style.left = "auto";
				}
				e.style.bottom = `${d}px`;
			}), document.addEventListener("mouseup", () => {
				this.isMinimizedBarDragging && (this.isMinimizedBarDragging = !1, e.style.transition = "all 0.3s ease", e.style.cursor = "grab");
			}), e.addEventListener("click", (e) => {
				if (a) {
					e.stopPropagation(), e.preventDefault();
					return;
				}
				this.restoreMinimizedWindow();
			});
		} else e.addEventListener("click", () => {
			this.restoreMinimizedWindow();
		});
		document.body.appendChild(e), this.minimizedBar = e;
	}
	restoreMinimizedWindow() {
		if (!this.window) {
			this.showChat();
			return;
		}
		this.removeMinimizedBar();
		let e = window.innerWidth <= 768;
		if (this.window.style.display = "block", this.setupResizeListener(), e && (this.window.style.transform = "translateY(100%)", requestAnimationFrame(() => {
			this.window && (this.window.style.transform = "translateY(0)");
		})), this.isVisible = !0, this.windowState = "normal", this.bubble) {
			this.bubble.style.display = "none";
			let e = this.bubble.messageElement;
			e instanceof HTMLElement && (e.style.display = "none");
		}
		this.hideInviteDialog(), this.config.onShowChat?.();
	}
	isCenterMaximized() {
		return this.windowState === "center-maximized";
	}
	getCenterMaximizedSize() {
		let e = window.innerWidth, t = window.innerHeight, n = e <= 768, r = n ? 0 : Math.max(16, Math.round(e * .04)), i = n ? 0 : Math.max(16, Math.round(t * .05)), a = Math.max(0, e - r * 2), o = Math.max(0, t - i * 2);
		return {
			width: Math.floor(Math.min(this.config.window?.centerMaxWidth || a, a)),
			height: Math.floor(Math.min(this.config.window?.centerMaxHeight || o, o))
		};
	}
	applyCenterMaximizedLayout() {
		if (!this.window) return;
		let e = window.innerWidth <= 768, { width: t, height: n } = this.getCenterMaximizedSize(), r = Math.max(0, Math.round((window.innerWidth - t) / 2)), i = Math.max(0, Math.round((window.innerHeight - n) / 2));
		Object.assign(this.window.style, {
			left: `${r}px`,
			top: `${i}px`,
			right: "auto",
			bottom: "auto",
			width: `${t}px`,
			height: `${n}px`,
			minHeight: e ? `${n}px` : "0",
			borderRadius: e ? "0" : "16px",
			zIndex: `${this.getCenterMaximizeZIndex() + 1}`
		});
	}
	getCenterMaximizeZIndex() {
		let e = Number(this.config.window?.zIndex);
		return Number.isFinite(e) && e > 0 ? e : 10002;
	}
	animateCenterMaximizeTransition(e, t) {
		let n = this.config.animation?.enabled === !1 || typeof window.matchMedia == "function" && window.matchMedia("(prefers-reduced-motion: reduce)").matches, r = e.getBoundingClientRect();
		this.cancelCenterMaximizeAnimation();
		let i = e.style.transition;
		e.style.transition = "none", t();
		let a = e.getBoundingClientRect();
		if (e.style.transition = i, n || !r.width || !r.height || !a.width || !a.height || typeof e.animate != "function") return;
		let o = e.animate([{
			transformOrigin: "top left",
			transform: `translate(${r.left - a.left}px, ${r.top - a.top}px) scale(${r.width / a.width}, ${r.height / a.height})`
		}, {
			transformOrigin: "top left",
			transform: "none"
		}], {
			duration: this.config.animation?.duration ?? 300,
			easing: this.config.animation?.type || "ease"
		});
		this.centerMaximizeAnimation = o, o.onfinish = () => {
			this.centerMaximizeAnimation === o && (this.centerMaximizeAnimation = null);
		};
	}
	cancelCenterMaximizeAnimation() {
		this.centerMaximizeAnimation?.cancel(), this.centerMaximizeAnimation = null;
	}
	createCenterMaximizeOverlay() {
		if (this.centerMaximizeOverlay) return this.centerMaximizeOverlay;
		let e = document.createElement("div");
		e.setAttribute("data-bytedesk-center-maximize-overlay", "true"), e.setAttribute("aria-hidden", "true");
		let t = this.config.animation?.enabled === !1 || typeof window.matchMedia == "function" && window.matchMedia("(prefers-reduced-motion: reduce)").matches;
		return e.style.cssText = `
      position: fixed;
      inset: 0;
      background: rgba(15, 23, 42, 0.45);
      z-index: ${this.getCenterMaximizeZIndex()};
      opacity: 0;
      transition: ${t ? "none" : `opacity ${this.config.animation?.duration ?? 300}ms ${this.config.animation?.type || "ease"}`};
    `, e.addEventListener("click", () => this.toggleCenterMaximize()), this.centerMaximizeOverlay = e, e;
	}
	showCenterMaximizeOverlay() {
		let e = this.createCenterMaximizeOverlay();
		e.parentElement || document.body.appendChild(e), window.requestAnimationFrame(() => {
			e.style.opacity = "1";
		});
	}
	removeCenterMaximizeOverlay() {
		this.centerMaximizeOverlay?.parentElement && this.centerMaximizeOverlay.parentElement.removeChild(this.centerMaximizeOverlay), this.centerMaximizeOverlay = null;
	}
	toggleCenterMaximize() {
		if (this.isDestroyed || !this.window) return;
		if (this.isInlineMode()) {
			N.warn("toggleCenterMaximize 仅支持弹窗（floating）模式");
			return;
		}
		this.windowState === "minimized" && this.restoreMinimizedWindow();
		let e = this.window, t = !this.isCenterMaximized();
		if (t) {
			let t = [
				"left",
				"top",
				"right",
				"bottom",
				"width",
				"height",
				"border-radius",
				"z-index"
			];
			this.centerMaximizeRestoreStyle = t.reduce((t, n) => (t[n] = e.style.getPropertyValue(n), t), {}), this.windowState = "center-maximized", this.animateCenterMaximizeTransition(e, () => this.applyCenterMaximizedLayout()), this.showCenterMaximizeOverlay(), this.bringWindowToFrontOfCenterOverlay(e);
		} else this.windowState = "normal", this.animateCenterMaximizeTransition(e, () => this.restoreWindowFromCenterMaximized(e)), this.removeCenterMaximizeOverlay();
		this.syncIframeCenterMaximizeState(t), this.config.onCenterMaximizeChange?.(t), N.info(`toggleCenterMaximize: ${t ? "居中放大" : "恢复原尺寸"}`);
	}
	bringWindowToFrontOfCenterOverlay(e) {
		e.style.zIndex = `${this.getCenterMaximizeZIndex() + 1}`;
	}
	restoreWindowFromCenterMaximized(e) {
		this.cancelCenterMaximizeAnimation();
		let t = this.centerMaximizeRestoreStyle;
		if (this.centerMaximizeRestoreStyle = null, t && this.window === e) {
			Object.entries(t).forEach(([t, n]) => {
				n ? e.style.setProperty(t, n) : e.style.removeProperty(t);
			}), e.style.minHeight = "";
			return;
		}
		this.updateChatWindowLayout();
	}
	exitCenterMaximizeForTeardown() {
		this.cancelCenterMaximizeAnimation(), this.isCenterMaximized() && (this.windowState = "normal", this.centerMaximizeRestoreStyle = null, this.removeCenterMaximizeOverlay());
	}
	updateChatWindowLayout() {
		if (!this.window) return;
		if (this.isCenterMaximized()) {
			this.applyCenterMaximizedLayout();
			return;
		}
		if (this.isInlineMode()) {
			if (this.isInlineFixedRightMode()) {
				let e = this.getInlineFixedRightWidth(), t = this.getInlineFixedRightTopOffset(), n = this.getInlineFixedRightBottomOffset();
				Object.assign(this.window.style, {
					position: "fixed",
					left: "auto",
					right: "0",
					top: `${t}px`,
					bottom: `${n}px`,
					width: `${e}px`,
					height: "auto",
					minHeight: "100vh",
					borderRadius: "0",
					boxShadow: "-8px 0 24px rgba(15, 23, 42, 0.08)",
					boxSizing: "border-box",
					paddingTop: "",
					paddingBottom: "",
					zIndex: `${this.config.inlineConfig?.zIndex || 1e4}`
				});
				return;
			}
			Object.assign(this.window.style, {
				position: "relative",
				left: "auto",
				right: "auto",
				top: "auto",
				bottom: "auto",
				width: "100%",
				height: "100%",
				minHeight: `${this.config.window?.height || 400}px`,
				borderRadius: "0",
				boxShadow: "none",
				boxSizing: "border-box",
				paddingTop: "",
				paddingBottom: ""
			});
			return;
		}
		let e = window.innerWidth <= 768, t = window.innerWidth, n = window.innerHeight;
		if (e) {
			Object.assign(this.window.style, {
				left: "0",
				right: "auto",
				top: "auto",
				bottom: "0",
				minHeight: "",
				width: "100%",
				height: "100vh",
				borderTopLeftRadius: "12px",
				borderTopRightRadius: "12px",
				borderBottomLeftRadius: "0",
				borderBottomRightRadius: "0",
				boxSizing: "border-box",
				paddingTop: "env(safe-area-inset-top)",
				paddingBottom: "env(safe-area-inset-bottom)"
			}), this.window.style.height = "100dvh";
			return;
		}
		let r = Math.min(this.config.window?.width || t * .9, t * .9), i = Math.min(this.config.window?.height || n * .9, n * .9);
		Object.assign(this.window.style, {
			width: `${r}px`,
			height: `${i}px`,
			left: this.config.placement === "bottom-left" ? `${this.config.marginSide}px` : "auto",
			right: this.config.placement === "bottom-right" ? `${this.config.marginSide}px` : "auto",
			top: "auto",
			bottom: `${this.config.marginBottom}px`,
			minHeight: "",
			borderRadius: "12px",
			boxShadow: "0 4px 24px rgba(0, 0, 0, 0.15)",
			boxSizing: "border-box",
			paddingTop: "",
			paddingBottom: "",
			zIndex: "10000"
		});
	}
	refreshChatIframeUrl() {
		if (!this.window) return;
		let e = this.window.querySelector("iframe");
		if (e) {
			let t = this.generateChatUrl();
			if (this.isSameChatUrl(e.src, t)) return;
			e.src = t;
		}
	}
	isSameChatUrl(e, t) {
		let n = /* @__PURE__ */ new Set([
			A,
			"draggable",
			E,
			w,
			D,
			O,
			T
		]), r = (e) => {
			try {
				let t = new URL(e, window.location.href);
				return n.forEach((e) => t.searchParams.delete(e)), t.searchParams.sort(), t.hash = "", t.toString();
			} catch {
				return null;
			}
		}, i = r(e), a = r(t);
		return i === null || a === null ? e === t : i === a;
	}
	setTheme(e) {
		this.setConfig({ theme: {
			...this.config.theme || {},
			...e
		} });
	}
	setConfig(e, t) {
		let n = this.mergeConfig(e, t), r = z(n), i = !1;
		if (this.pendingEmbedPolicyKey !== void 0 && r !== this.pendingEmbedPolicyKey && (Object.prototype.hasOwnProperty.call(e, "chatConfig") || Object.prototype.hasOwnProperty.call(e, "apiUrl")) && (++this.embedPolicyRevision, this.pendingEmbedPolicyKey = void 0, i = this.embedInitStarted && !this.embedInitFinished), this.embedInitStarted && r !== this.allowedEmbedPolicyKey && r !== z(this.config)) {
			let i = ++this.embedPolicyRevision;
			this.pendingEmbedPolicyKey = r, this.authorizeEmbed(n).then((n) => {
				i === this.embedPolicyRevision && (this.pendingEmbedPolicyKey = void 0, n && !this.isDestroyed ? (this.allowedEmbedPolicyKey = r, this.setConfig(e, t), this.embedInitFinished || this.init()) : !this.isDestroyed && this.embedInitStarted && !this.embedInitFinished && this.init());
			});
			return;
		}
		let a = this.config;
		this.config = this.mergeConfig(e, t), i && this.init(), Object.prototype.hasOwnProperty.call(e, "showHistoryButton") && this.syncHistoryButtonToIframe(this.config.showHistoryButton === !0), this.hasWindowControlUpdate(e) && (this.isCenterMaximized() && !this.getWindowControlVisibility().centerMaximizeButton && this.toggleCenterMaximize(), this.syncWindowControlsToIframe());
		let o = this.getPrimaryActionFromConfig(e), s = Object.prototype.hasOwnProperty.call(e, "chatPath"), c = Object.prototype.hasOwnProperty.call(e, "buttonConfig");
		s || (o ? this.syncChatPathByAction(o) : c && this.syncChatPathByAction("chat")), P(this.config), e.apiUrl && e.apiUrl !== a.apiUrl && this.setupApiUrl();
		let l = !!(this.bubbleContainer && document.body.contains(this.bubbleContainer) || this.inviteDialog && document.body.contains(this.inviteDialog)), u = a.mode !== this.config.mode;
		if (l && !u && this.refreshFloatingUi(), this.windowState === "minimized" && this.minimizedBar && this.showMinimizedBar(), this.window && this.isElementAttached(this.window) && e.tabsConfig && !u) {
			this.exitCenterMaximizeForTeardown();
			let e = this.window.style.display !== "none";
			if (this.detachChatWindowForRebuild(), e) {
				this.createChatWindow();
				let e = this.window;
				e && (e.style.display = "block");
			}
		}
		if (u && this.window && this.isElementAttached(this.window)) {
			this.isCenterMaximized() && (this.restoreWindowFromCenterMaximized(this.window), this.windowState = "normal", this.removeCenterMaximizeOverlay(), this.syncIframeCenterMaximizeState(!1));
			let e = a.mode === "inline" ? "inline" : "floating";
			this.setViewMode(this.isInlineMode() ? "inline" : "floating", {
				mode: e,
				inlineConfig: a.inlineConfig
			}), this.config.onConfigChange?.(this.config);
			return;
		}
		this.window && this.isElementAttached(this.window) && (this.updateChatWindowLayout(), (e.theme || e.locale || e.chatConfig || e.htmlUrl || e.chatPath || e.threadPath || e.webrtcPath || e.callPath || e.ticketPath || e.tabsConfig || Object.prototype.hasOwnProperty.call(e, "draggable")) && this.refreshChatIframeUrl()), this.config.onConfigChange?.(this.config);
	}
	getPrimaryActionFromConfig(e) {
		let t = e.buttonConfig?.action;
		return t && [
			"chat",
			"thread",
			"webrtc",
			"call",
			"ticket"
		].includes(t) ? t : null;
	}
	syncChatPathByAction(e) {
		switch (e) {
			case "thread":
				this.config.chatPath = this.normalizePath(this.config.threadPath, "/chat/thread");
				break;
			case "webrtc":
				this.config.chatPath = this.normalizePath(this.config.webrtcPath, "/webrtc");
				break;
			case "call":
				this.config.chatPath = this.normalizePath(this.config.callPath, "/call");
				break;
			case "ticket":
				this.config.chatPath = this.normalizePath(this.config.ticketPath, "/ticket/history");
				break;
			default: this.config.chatPath = "/chat";
		}
	}
	getDefaultConfig() {
		return {
			isDebug: !1,
			forceRefresh: !1,
			htmlUrl: "https://cdn.weiyuai.cn",
			apiUrl: "https://api.weiyuai.cn",
			chatPath: "/chat",
			threadPath: "/chat/thread",
			webrtcPath: "/webrtc",
			callPath: "/call",
			ticketPath: "/ticket/history",
			placement: "bottom-right",
			marginBottom: 20,
			marginSide: 20,
			autoPopup: !1,
			inviteConfig: {
				show: !1,
				text: "邀请您加入对话",
				acceptText: "开始对话",
				rejectText: "稍后再说"
			},
			tabsConfig: { ...this.getDefaultTabsConfig() },
			bubbleConfig: {
				show: !0,
				icon: "👋",
				title: "需要帮助吗？",
				subtitle: "点击开始对话"
			},
			buttonConfig: {
				show: !0,
				width: 60,
				height: 60,
				onClick: () => {
					this.showChat();
				}
			},
			feedbackConfig: {
				enabled: !1,
				trigger: "selection",
				showOnSelection: !0,
				selectionText: "文档反馈",
				askAiText: "问AI",
				buttonText: "文档反馈",
				dialogTitle: "提交意见反馈",
				placeholder: "请描述您的问题或优化建议",
				submitText: "提交反馈",
				cancelText: "取消",
				successMessage: "反馈已提交，感谢您的意见！",
				categoryNames: [
					"错别字、拼写错误",
					"链接跳转有问题",
					"文档和实操过程不一致",
					"文档难以理解",
					"建议或其他"
				],
				requiredTypes: !1,
				typesSectionTitle: "问题类型",
				typesDescription: "（多选）",
				submitScreenshot: !0
			},
			chatConfig: {
				org: "df_org_uid",
				t: "2",
				sid: "df_rt_uid"
			},
			animation: {
				enabled: !0,
				duration: 300,
				type: "ease"
			},
			theme: {
				mode: "system",
				textColor: "#ffffff",
				backgroundColor: "#0066FF"
			},
			minimizedBarConfig: {},
			window: {
				width: 380,
				height: 640
			},
			draggable: !0,
			locale: "zh-cn"
		};
	}
	getDefaultTabsConfig() {
		return {
			help: !1,
			thread: !1,
			messages: !1
		};
	}
	getEffectiveButtonConfigs() {
		let e = Array.isArray(this.config.buttonsConfig) ? this.config.buttonsConfig.filter((e) => !!e) : [];
		return e.length > 0 ? e : [this.config.buttonConfig || {}];
	}
	hasVisibleButtons() {
		return this.getEffectiveButtonConfigs().some((e) => e.show !== !1);
	}
	isMultiButtonLayout(e) {
		return (e || this.getEffectiveButtonConfigs()).filter((e) => e.show !== !1).length > 1;
	}
	applyConfiguredButtonVisibility() {
		let e = this.getEffectiveButtonConfigs();
		this.buttonElements.forEach((t, n) => {
			let r = e[n];
			t.style.display = r?.show === !1 ? "none" : "flex";
		});
	}
	hideBubbleMessageElement() {
		let e = this.bubble?.messageElement;
		e instanceof HTMLElement && (this.stopBubbleMessageTransition(), e.style.display = "none", this.stopBubbleMessageRotation());
	}
	triggerButtonAction(e) {
		if (e.onClick) {
			e.onClick();
			return;
		}
		switch (e.action) {
			case "thread":
				this.showThread();
				break;
			case "webrtc":
				this.showWebrtc();
				break;
			case "call":
				this.showCall();
				break;
			case "ticket":
				this.showTicket();
				break;
			default: this.showChat();
		}
	}
	hideButtonPreview() {
		this.buttonPreviewHideTimer &&= (window.clearTimeout(this.buttonPreviewHideTimer), null), this.buttonPreviewElement?.parentElement && this.buttonPreviewElement.parentElement.removeChild(this.buttonPreviewElement), this.buttonPreviewElement = null;
	}
	cancelButtonPreviewHide() {
		this.buttonPreviewHideTimer &&= (window.clearTimeout(this.buttonPreviewHideTimer), null);
	}
	scheduleHideButtonPreview() {
		this.cancelButtonPreviewHide(), this.buttonPreviewHideTimer = window.setTimeout(() => {
			this.hideButtonPreview();
		}, 120);
	}
	showButtonPreview(e, t) {
		if (!t.previewImageUrl) {
			this.hideButtonPreview();
			return;
		}
		this.hideButtonPreview();
		let n = document.createElement("div"), r = this.config.theme?.mode === "dark", i = document.createElement("img"), a = document.createElement("div"), o = e.getBoundingClientRect(), s = Math.min(Math.max(12, o.top + o.height / 2 - 110), Math.max(12, window.innerHeight - 232)), c = this.config.placement === "bottom-left" ? Math.min(window.innerWidth - 180 - 12, o.right + 14) : Math.max(12, o.left - 180 - 14);
		n.style.cssText = `
      position: fixed;
      top: ${s}px;
      left: ${c}px;
      width: 180px;
      padding: 10px;
      border-radius: 16px;
      background: ${r ? "rgba(17, 24, 39, 0.96)" : "rgba(255, 255, 255, 0.98)"};
      box-shadow: 0 12px 32px rgba(0, 0, 0, ${r ? "0.34" : "0.18"});
      border: 1px solid ${r ? "rgba(255,255,255,0.08)" : "rgba(15,23,42,0.08)"};
      z-index: 10001;
      pointer-events: auto;
      display: flex;
      flex-direction: column;
      gap: 8px;
      cursor: pointer;
    `, i.src = t.previewImageUrl, i.alt = t.previewImageAlt || t.text || "preview image", i.style.cssText = "\n      width: 100%;\n      aspect-ratio: 1 / 1;\n      object-fit: contain;\n      background: white;\n      border-radius: 12px;\n      display: block;\n    ", a.textContent = t.previewImageAlt || t.text || "", a.style.cssText = `
      color: ${r ? "#e5e7eb" : "#0f172a"};
      font-size: 12px;
      line-height: 1.4;
      text-align: center;
      word-break: break-word;
    `, n.appendChild(i), a.textContent && n.appendChild(a), n.addEventListener("mouseenter", () => {
			this.cancelButtonPreviewHide();
		}), n.addEventListener("mouseleave", () => {
			this.scheduleHideButtonPreview();
		}), n.addEventListener("click", () => {
			window.open(t.previewImageUrl, "_blank", "noopener,noreferrer");
		}), document.body.appendChild(n), this.buttonPreviewElement = n;
	}
	createButtonElement(e, t, n) {
		let r = document.createElement("button"), i = n?.isMultiLayout === !0, a = e.width || 60, o = e.height || 60, s = !!e.text, c = Math.max(a, o), l = i ? c : a, u = i ? c : o, d = i ? 0 : u / 2, f = !i && s ? Math.max(14, Math.round(u * .3)) : 0, p = this.config.theme?.mode === "dark", m = p ? "#3B82F6" : "#0066FF", h = this.config.theme?.backgroundColor || m, g = this.config.theme?.textColor || "#ffffff", _ = i ? "none" : `0 4px 16px rgba(0, 0, 0, ${p ? "0.3" : "0.12"})`, v = i && !n?.isLastButton ? `1px solid rgba(255, 255, 255, ${p ? "0.14" : "0.28"})` : "none", y = i ? "translateY(-1px)" : "scale(1.1)";
		r.style.cssText = `
      background-color: ${i ? "transparent" : h};
      width: ${!i && s ? "auto" : `${l}px`};
      min-width: ${!i && s ? `${Math.max(l, u)}px` : `${l}px`};
      height: ${u}px;
      border-radius: ${d}px;
      border: none;
      border-bottom: ${v};
      cursor: ${this.config.draggable ? "move" : "pointer"};
      display: ${e.show === !1 ? "none" : "flex"};
      align-items: center;
      justify-content: center;
      box-shadow: ${_};
      transition: all 0.3s ease;
      outline: none;
      position: relative;
      user-select: none;
      padding: 0 ${f}px;
      white-space: nowrap;
    `;
		let b = document.createElement("div");
		if (b.style.cssText = `
      display: flex;
      align-items: center;
      justify-content: center;
      flex-direction: ${i && e.text ? "column" : "row"};
      gap: ${i ? "4px" : s ? "6px" : "8px"};
      width: ${!i && s ? "auto" : "100%"};
      height: 100%;
      min-width: 0;
    `, e.icon) {
			let t = document.createElement("span");
			t.textContent = e.icon, t.style.fontSize = `${u * (i ? .34 : .4)}px`, t.style.lineHeight = "1", b.appendChild(t);
		} else {
			let e = document.createElement("div");
			e.innerHTML = "\n        <svg width=\"28\" height=\"28\" viewBox=\"0 0 24 24\" fill=\"none\" xmlns=\"http://www.w3.org/2000/svg\">\n          <path d=\"M12 22C17.5228 22 22 17.5228 22 12C22 6.47715 17.5228 2 12 2C6.47715 2 2 6.47715 2 12C2 14.663 3.04094 17.0829 4.73812 18.875L2.72681 21.1705C2.44361 21.4937 2.67314 22 3.10288 22H12Z\" fill=\"white\"/>\n        </svg>\n      ", b.appendChild(e);
		}
		if (e.text) {
			let t = document.createElement("span");
			t.textContent = e.text, t.style.cssText = `
        color: ${g};
        font-size: ${u * (i ? .16 : .25)}px;
        white-space: nowrap;
        line-height: 1.1;
        text-align: center;
        max-width: ${i ? `${l - 8}px` : "none"};
        overflow: hidden;
        text-overflow: ellipsis;
      `, b.appendChild(t);
		}
		return r.appendChild(b), r.addEventListener("mouseenter", () => {
			this.cancelButtonPreviewHide(), r.style.transform = y, i && (r.style.backgroundColor = "rgba(255, 255, 255, 0.12)"), e.previewImageUrl && this.showButtonPreview(r, e);
		}), r.addEventListener("mouseleave", () => {
			r.style.transform = i ? "translateY(0)" : "scale(1)", i && (r.style.backgroundColor = "transparent"), e.previewImageUrl && this.scheduleHideButtonPreview();
		}), r.addEventListener("click", () => {
			if (this.dragDidMove) {
				this.dragDidMove = !1;
				return;
			}
			N.debug("bubble click", e.action || "chat"), t instanceof HTMLElement && this.hideBubbleMessageElement(), this.triggerButtonAction(e);
		}), r.addEventListener("contextmenu", (e) => {
			this.showContextMenu(e);
		}), r.messageElement = t, r;
	}
	async init() {
		if (this.isDestroyed) {
			N.warn("BytedeskWeb 已销毁，跳过初始化");
			return;
		}
		this.embedInitStarted = !0;
		let e = z(this.config), t = this.embedPolicyRevision;
		if (!await this.authorizeEmbed(this.config) || this.isDestroyed || t !== this.embedPolicyRevision || e !== z(this.config)) return;
		this.allowedEmbedPolicyKey = e;
		let n = this.hasVisibleButtons();
		if (await this._initVisitor(), !(this.isDestroyed || t !== this.embedPolicyRevision)) {
			if (n) {
				if (await this._browseVisitor(), this.isDestroyed || t !== this.embedPolicyRevision) return;
			} else N.debug("buttonConfig.show=false，跳过自动发送浏览记录");
			if (this.isFloatingMode()) {
				if (this.createBubble(), this.isDestroyed || (this.createInviteDialog(), this.isDestroyed)) return;
			} else {
				if (this.createChatWindow(), this.isDestroyed) return;
				this.config.inlineConfig?.autoShow !== !1 && this.showChat();
			}
			if (this.setupMessageListener(), this.setupResizeListener(), !this.isDestroyed) {
				if (this.embedInitFinished = !0, this.config.feedbackConfig?.enabled && (this.config.isDebug && N.debug("BytedeskWeb: 开始初始化文档反馈功能，document.readyState:", document.readyState), this.initFeedbackFeature(), document.readyState !== "complete")) {
					this.config.isDebug && N.debug("BytedeskWeb: DOM未完全加载，设置备用初始化");
					let e = () => {
						this.config.isDebug && N.debug("BytedeskWeb: window load事件触发，重新初始化反馈功能"), this.initFeedbackFeature(), window.removeEventListener("load", e);
					};
					window.addEventListener("load", e);
					let t = () => {
						this.config.isDebug && N.debug("BytedeskWeb: DOMContentLoaded事件触发，重新初始化反馈功能"), setTimeout(() => this.initFeedbackFeature(), 100), document.removeEventListener("DOMContentLoaded", t);
					};
					document.readyState === "loading" && document.addEventListener("DOMContentLoaded", t);
				}
				if (n) {
					if (this._getUnreadMessageCount(), this.isDestroyed) return;
				} else N.debug("buttonConfig.show=false，跳过自动获取未读消息数");
				if (this.isFloatingMode() && this.config.autoPopup) {
					if (this.isDestroyed) return;
					setTimeout(() => {
						this.showChat();
					}, this.config.autoPopupDelay || 1e3);
				}
				if (!this.isDestroyed && this.isFloatingMode() && this.config.inviteConfig?.show) {
					if (this.isDestroyed) return;
					setTimeout(() => {
						this.showInviteDialog();
					}, this.config.inviteConfig.delay || 3e3);
				}
			}
		}
	}
	async _initVisitor() {
		if (this.initVisitorPromise) return N.debug("访客初始化请求正在进行中，返回现有Promise"), this.initVisitorPromise;
		let e = localStorage.getItem(n), t = localStorage.getItem(r);
		N.debug("localUid: ", e), N.debug("localVisitorUid: ", t);
		let i = this.config.chatConfig?.visitorUid && t ? this.config.chatConfig?.visitorUid === t : !0;
		return e && t && i ? (N.debug("访客信息相同，直接返回本地访客信息"), this.config.onVisitorInfo?.(e || "", t || ""), {
			uid: e,
			visitorUid: t
		}) : (N.debug("开始创建访客初始化Promise"), this.initVisitorPromise = import("../../apis/visitor/index.js").then(async ({ initVisitor: i }) => {
			try {
				let a = {
					uid: String(this.config.chatConfig?.uid || e || ""),
					visitorUid: String(this.config.chatConfig?.visitorUid || t || ""),
					orgUid: String(this.config.chatConfig?.org || ""),
					nickname: String(this.config.chatConfig?.name || ""),
					avatar: String(this.config.chatConfig?.avatar || ""),
					mobile: String(this.config.chatConfig?.mobile || ""),
					email: String(this.config.chatConfig?.email || ""),
					note: String(this.config.chatConfig?.note || ""),
					channel: String(this.config.chatConfig?.channel || ""),
					extra: typeof this.config.chatConfig?.extra == "string" ? this.config.chatConfig.extra : JSON.stringify(this.config.chatConfig?.extra || {}),
					vipLevel: String(this.config.chatConfig?.vipLevel || ""),
					debug: this.config.chatConfig?.debug || !1,
					settingsUid: this.config.chatConfig?.settingsUid || "",
					loadHistory: this.config.chatConfig?.loadHistory || !1
				}, o = await i(a);
				return N.debug("访客初始化API响应:", o.data, a), o.data?.code === 200 ? (o.data?.data?.uid && (localStorage.setItem(n, o.data.data.uid), N.debug("已保存uid到localStorage:", o.data.data.uid)), o.data?.data?.visitorUid && (localStorage.setItem(r, o.data.data.visitorUid), N.debug("已保存visitorUid到localStorage:", o.data.data.visitorUid)), o.data?.data && (N.debug("触发onVisitorInfo回调"), this.config.onVisitorInfo?.(o.data.data.uid || "", o.data.data.visitorUid || "")), o.data.data) : (N.error("访客初始化失败:", o.data?.message), null);
			} catch (e) {
				return N.error("访客初始化出错:", e), null;
			} finally {
				N.debug("访客初始化Promise完成，清除引用"), this.initVisitorPromise = null;
			}
		}), this.initVisitorPromise);
	}
	async _browseVisitor() {
		try {
			let r = localStorage.getItem(t);
			if (r) {
				let e = parseInt(r), t = Date.now(), n = 36e5;
				if (!Number.isNaN(e) && t - e < n) {
					let r = Math.ceil((n - (t - e)) / 1e3 / 60);
					N.warn(`浏览记录1小时内最多发送一次，还需等待 ${r} 分钟`);
					return;
				}
			}
			let i = localStorage.getItem(e);
			if (i) {
				let t = parseInt(i), n = Date.now(), r = 36e5;
				if (n - t < r) {
					let e = Math.ceil((r - (n - t)) / 1e3 / 60);
					N.warn(`浏览记录发送失败后1小时内禁止发送，还需等待 ${e} 分钟`);
					return;
				}
				localStorage.removeItem(e);
			}
			let a = window.location.href, o = document.title, s = document.referrer, c = navigator.userAgent, l = this.getBrowserInfo(c), u = this.getOSInfo(c), d = this.getDeviceInfo(c), f = `${screen.width}x${screen.height}`, p = new URLSearchParams(window.location.search), m = p.get("utm_source") || void 0, h = p.get("utm_medium") || void 0, g = p.get("utm_campaign") || void 0, _ = localStorage.getItem(n), v = {
				url: a,
				title: o,
				referrer: s,
				userAgent: c,
				operatingSystem: u,
				browser: l,
				deviceType: d,
				screenResolution: f,
				utmSource: m,
				utmMedium: h,
				utmCampaign: g,
				status: "ONLINE",
				visitorUid: String(this.config.chatConfig?.uid || _ || ""),
				orgUid: this.config.chatConfig?.org || "",
				channel: String(this.config.chatConfig?.channel || "")
			};
			if (!v.visitorUid) {
				N.warn("访客uid为空，跳过browse操作");
				return;
			}
			localStorage.setItem(t, Date.now().toString());
			let { browse: y } = await import("../../apis/visitor/index.js"), b = await y(v);
			b.data?.code === 200 ? localStorage.removeItem(e) : (N.error("浏览记录发送失败:", b.data?.message), localStorage.setItem(e, Date.now().toString()), N.warn("已记录浏览记录发送失败时间，1小时内将禁止再次发送"));
		} catch (t) {
			N.error("发送浏览记录时出错:", t), localStorage.setItem(e, Date.now().toString()), N.warn("已记录浏览记录发送失败时间，1小时内将禁止再次发送");
		}
	}
	getBrowserInfo(e) {
		return e.includes("Chrome") ? "Chrome" : e.includes("Firefox") ? "Firefox" : e.includes("Safari") ? "Safari" : e.includes("Edge") ? "Edge" : e.includes("Opera") ? "Opera" : "Unknown";
	}
	getOSInfo(e) {
		return e.includes("Windows") ? "Windows" : e.includes("Mac") ? "macOS" : e.includes("Linux") ? "Linux" : e.includes("Android") ? "Android" : e.includes("iOS") ? "iOS" : "Unknown";
	}
	getDeviceInfo(e) {
		return e.includes("Mobile") ? "Mobile" : e.includes("Tablet") ? "Tablet" : "Desktop";
	}
	async _getUnreadMessageCount() {
		return this.getUnreadMessageCountPromise ? (N.debug("获取未读消息数请求正在进行中，返回现有Promise"), this.getUnreadMessageCountPromise) : (this.getUnreadMessageCountPromise = import("../../apis/message/index.js").then(async ({ getUnreadMessageCount: e }) => {
			try {
				let t = String(this.config.chatConfig?.visitorUid || ""), i = localStorage.getItem(n), a = localStorage.getItem(r), o = {
					uid: i || "",
					visitorUid: t || a || "",
					orgUid: this.config.chatConfig?.org || ""
				};
				if (o.uid === "") return 0;
				let s = await e(o);
				return s.data?.code === 200 ? (this.setUnreadMessageCount(s.data.data || 0), s.data.data || 0) : 0;
			} catch (e) {
				return N.error("获取未读消息数出错:", e), 0;
			} finally {
				this.getUnreadMessageCountPromise = null;
			}
		}), this.getUnreadMessageCountPromise);
	}
	async getUnreadMessageCount() {
		return this._getUnreadMessageCount();
	}
	async initVisitor() {
		return this._initVisitor();
	}
	async browseVisitor() {
		return this._browseVisitor();
	}
	clearBrowseFailedLimit() {
		localStorage.removeItem(e), localStorage.removeItem(t), N.info("已清除浏览记录发送失败的限制");
	}
	clearVisitorInfo() {
		localStorage.removeItem(n), localStorage.removeItem(r), N.info("已清除本地访客信息");
	}
	async forceInitVisitor() {
		return this.clearVisitorInfo(), this.initVisitorPromise = null, this._initVisitor();
	}
	removeUnreadBadgeElement() {
		if (!this.bubble) return;
		let e = this.bubble.querySelector(".bytedesk-unread-badge");
		e && e.remove();
	}
	renderUnreadBadge() {
		if (N.debug("renderUnreadBadge() 被调用", {
			mode: this.unreadBadgeMode,
			count: this.unreadBadgeCount
		}), !this.hasVisibleButtons()) {
			this.removeUnreadBadgeElement(), N.debug("renderUnreadBadge: 当前没有可见按钮，不显示角标");
			return;
		}
		if (!this.bubble) {
			N.debug("renderUnreadBadge: bubble 不存在");
			return;
		}
		if (this.unreadBadgeMode === "hidden") {
			this.removeUnreadBadgeElement();
			return;
		}
		let e = this.bubble.querySelector(".bytedesk-unread-badge");
		e || (e = document.createElement("div"), e.className = "bytedesk-unread-badge", this.bubble.appendChild(e));
		let t = this.unreadBadgeMode === "count";
		e.style.cssText = `
      position: absolute;
      top: -4px;
      right: 2px;
      min-width: ${t ? "18px" : "10px"};
      width: ${t ? "auto" : "10px"};
      height: ${t ? "18px" : "10px"};
      padding: ${t ? "0 4px" : "0"};
      background: #ff4d4f;
      color: white;
      font-size: 12px;
      font-weight: bold;
      line-height: 1;
      border-radius: 999px;
      display: flex;
      align-items: center;
      justify-content: center;
      box-shadow: 0 2px 5px rgba(0, 0, 0, 0.2);
      border: 2px solid white;
      box-sizing: border-box;
      pointer-events: none;
      z-index: 1;
    `, e.textContent = t ? this.unreadBadgeCount > 99 ? "99+" : this.unreadBadgeCount.toString() : "";
	}
	setUnreadMessageCount(e) {
		let t = Number.isFinite(e) ? Math.max(0, Math.floor(e)) : 0;
		return this.unreadBadgeCount = t, this.unreadBadgeMode = t > 0 ? "count" : "hidden", this.renderUnreadBadge(), t;
	}
	showUnreadDot() {
		this.unreadBadgeCount = 0, this.unreadBadgeMode = "dot", this.renderUnreadBadge();
	}
	clearUnreadBadge() {
		this.unreadBadgeCount = 0, this.unreadBadgeMode = "hidden", this.removeUnreadBadgeElement();
	}
	async clearUnreadMessages() {
		return this.clearUnreadMessagesPromise ? (N.debug("清空未读消息请求正在进行中，返回现有Promise"), this.clearUnreadMessagesPromise) : (this.clearUnreadMessagesPromise = import("../../apis/message/index.js").then(async ({ clearUnreadMessages: e }) => {
			try {
				let t = String(this.config.chatConfig?.visitorUid || ""), i = localStorage.getItem(n), a = localStorage.getItem(r), o = {
					uid: i || "",
					visitorUid: t || a || "",
					orgUid: this.config.chatConfig?.org || ""
				}, s = await e(o);
				return N.debug("清空未读消息数:", s.data, o), s.data.code === 200 ? (N.info("清空未读消息数成功:", s.data), this.clearUnreadBadge(), s.data.data || 0) : (N.error("清空未读消息数失败:", s.data.message), 0);
			} catch (e) {
				return N.error("清空未读消息数出错:", e), 0;
			} finally {
				this.clearUnreadMessagesPromise = null;
			}
		}), this.clearUnreadMessagesPromise);
	}
	getBubbleMessages() {
		let e = this.config.bubbleConfig?.messages;
		if (Array.isArray(e) && e.length > 0) {
			let t = e.filter((e) => !!e && (!!e.icon || !!e.title || !!e.subtitle));
			if (t.length > 0) return t;
		}
		return [{
			icon: this.config.bubbleConfig?.icon,
			title: this.config.bubbleConfig?.title,
			subtitle: this.config.bubbleConfig?.subtitle
		}];
	}
	getBubbleSwitchMode() {
		return this.config.bubbleConfig?.switchMode || "fade";
	}
	buildBubbleMessageContentNode(e) {
		let t = document.createElement("div");
		t.style.cssText = `
      display: flex;
      align-items: center;
      gap: 8px;
      flex-direction: ${this.config.placement === "bottom-left" ? "row" : "row-reverse"};
      box-sizing: border-box;
    `, t.setAttribute("data-bytedesk-bubble-content", "true"), t.setAttribute("data-placement", this.config.placement || "bottom-right");
		let n = document.createElement("span");
		n.setAttribute("data-bytedesk-bubble-role", "icon"), n.style.fontSize = "20px", n.textContent = e.icon || "", t.appendChild(n);
		let r = document.createElement("div");
		r.style.cssText = "min-width: 0; flex: 1;";
		let i = document.createElement("div");
		i.setAttribute("data-bytedesk-bubble-role", "title"), i.style.fontWeight = "bold", i.style.color = this.config.theme?.mode === "dark" ? "#e5e7eb" : "#1f2937", i.style.marginBottom = "4px", i.style.textAlign = this.config.placement === "bottom-left" ? "left" : "right", i.textContent = e.title || "", r.appendChild(i);
		let a = document.createElement("div");
		return a.setAttribute("data-bytedesk-bubble-role", "subtitle"), a.style.fontSize = "0.9em", a.style.color = this.config.theme?.mode === "dark" ? "#9ca3af" : "#4b5563", a.style.textAlign = this.config.placement === "bottom-left" ? "left" : "right", a.textContent = e.subtitle || "", r.appendChild(a), t.appendChild(r), {
			messageContent: t,
			iconSpan: n,
			title: i,
			subtitle: a
		};
	}
	buildBubbleTickerItemNode(e, t, n) {
		let r = document.createElement("div");
		r.style.cssText = `
      position: relative;
      width: ${t ? `${t}px` : "auto"};
      padding-bottom: 10px;
      box-sizing: border-box;
      display: block;
    `;
		let i = document.createElement("div");
		i.style.cssText = `
      background: ${this.config.theme?.mode === "dark" ? "#1f2937" : "white"};
      color: ${this.config.theme?.mode === "dark" ? "#e5e7eb" : "#1f2937"};
      padding: 12px 16px;
      border-radius: 8px;
      box-shadow: 0 2px 12px rgba(0, 0, 0, 0.1);
      max-width: 220px;
      position: relative;
      box-sizing: border-box;
      width: ${t ? `${t}px` : "auto"};
      min-height: ${n ? `${n - 10}px` : "auto"};
    `;
		let { messageContent: a } = this.buildBubbleMessageContentNode(e);
		return t && (a.style.width = `${Math.max(0, t - 32)}px`), i.appendChild(a), r.appendChild(i), r;
	}
	destroyBubbleTicker() {
		this.bubbleTickerStyleElement?.parentElement && this.bubbleTickerStyleElement.parentElement.removeChild(this.bubbleTickerStyleElement), this.bubbleTickerStyleElement = null, this.bubbleTickerTrackElement?.parentElement && this.bubbleTickerTrackElement.parentElement.removeChild(this.bubbleTickerTrackElement), this.bubbleTickerTrackElement = null;
	}
	setBubbleTickerRunning(e) {
		this.bubbleTickerTrackElement && (this.bubbleTickerTrackElement.style.animationPlayState = e ? "running" : "paused");
	}
	initBubbleTicker(e) {
		let t = this.bubbleMessageViewportElement, n = e || this.bubble?.messageElement || t?.parentElement;
		if (!(t instanceof HTMLElement)) return;
		if (this.destroyBubbleTicker(), this.bubbleMessages.length <= 1) {
			this.bubbleMessageContentElement && !t.contains(this.bubbleMessageContentElement) && t.appendChild(this.bubbleMessageContentElement), this.renderBubbleMessage(0);
			return;
		}
		if (!(n instanceof HTMLElement)) return;
		let r = document.createElement("div");
		r.style.cssText = "\n      position: absolute;\n      visibility: hidden;\n      pointer-events: none;\n      left: 0;\n      top: 0;\n      z-index: -1;\n      width: max-content;\n      max-width: 220px;\n    ", n.appendChild(r);
		let i = this.bubbleMessages.map((e) => {
			let t = this.buildBubbleTickerItemNode(e);
			return r.appendChild(t), t;
		}), a = i.reduce((e, t) => Math.max(e, t.offsetHeight), 0), o = i.reduce((e, t) => Math.max(e, t.offsetWidth), 0);
		if (n.removeChild(r), !a || !o) return;
		t.style.width = `${o}px`, this.syncBubbleViewportHeight(a, !1);
		let s = document.createElement("div");
		s.style.cssText = `
      position: relative;
      display: flex;
      flex-direction: column;
      width: ${o}px;
      will-change: transform;
    `, [...this.bubbleMessages, ...this.bubbleMessages].forEach((e) => {
			let t = this.buildBubbleTickerItemNode(e, o, a);
			t.style.height = `${a}px`, t.style.minHeight = `${a}px`, s.appendChild(t);
		});
		let c = a * this.bubbleMessages.length, l = Math.max(1.6, Number(this.config.bubbleConfig?.rotateInterval || 3e3) / 1e3) * this.bubbleMessages.length, u = `bytedeskBubbleTicker_${Date.now()}_${Math.random().toString(36).slice(2, 8)}`, d = document.createElement("style");
		d.textContent = `
      @keyframes ${u} {
        from { transform: translateY(0); }
        to { transform: translateY(-${c}px); }
      }
    `, document.head.appendChild(d), s.style.animation = `${u} ${l}s linear infinite`, s.style.animationPlayState = "paused", t.appendChild(s), this.bubbleTickerTrackElement = s, this.bubbleTickerStyleElement = d, this.bubbleMessageIndex = 0;
	}
	renderBubbleMessage(e) {
		if (!this.bubbleMessages.length) return;
		if (this.getBubbleSwitchMode() === "ticker") {
			this.bubbleMessageIndex = (e % this.bubbleMessages.length + this.bubbleMessages.length) % this.bubbleMessages.length, this.syncBubbleViewportHeight();
			return;
		}
		if (!this.bubbleIconElement || !this.bubbleTitleElement || !this.bubbleSubtitleElement) return;
		let t = this.bubbleMessages.length;
		this.bubbleMessageIndex = (e % t + t) % t;
		let n = this.bubbleMessages[this.bubbleMessageIndex];
		this.bubbleIconElement.textContent = n.icon || "", this.bubbleTitleElement.textContent = n.title || "", this.bubbleSubtitleElement.textContent = n.subtitle || "", this.syncBubbleViewportHeight();
	}
	syncBubbleViewportHeight(e, t = !1) {
		if (!(this.bubbleMessageViewportElement instanceof HTMLElement)) return;
		let n = e ?? this.bubbleMessageContentElement?.offsetHeight ?? 0;
		n && (this.bubbleMessageViewportElement.style.transition = t ? "height 0.3s ease" : "none", this.bubbleMessageViewportElement.style.height = `${n}px`);
	}
	cleanupPendingBubbleMessage() {
		this.bubblePendingMessageElement?.parentElement && this.bubblePendingMessageElement.parentElement.removeChild(this.bubblePendingMessageElement), this.bubblePendingMessageElement = null;
	}
	stopBubbleMessageTransition() {
		this.bubbleMessageTransitionTimer !== null && (window.clearTimeout(this.bubbleMessageTransitionTimer), this.bubbleMessageTransitionTimer = null), this.setBubbleTickerRunning(!1), this.cleanupPendingBubbleMessage(), this.bubbleMessageViewportElement && (this.bubbleMessageViewportElement.style.transition = ""), this.bubbleMessageContentElement && (this.bubbleMessageContentElement.style.transition = "", this.bubbleMessageContentElement.style.transform = "translateY(0)", this.bubbleMessageContentElement.style.opacity = "1");
	}
	transitionBubbleMessage(e) {
		let t = this.bubble?.messageElement;
		if (!(t instanceof HTMLElement) || t.style.display === "none") {
			this.renderBubbleMessage(e);
			return;
		}
		let n = this.getBubbleSwitchMode();
		if (n === "ticker") {
			this.renderBubbleMessage(e), this.setBubbleTickerRunning(!0);
			return;
		}
		if (this.stopBubbleMessageTransition(), n === "slide-up") {
			let t = this.bubbleMessageViewportElement, n = this.bubbleMessageContentElement;
			if (!(t instanceof HTMLElement) || !(n instanceof HTMLElement) || !n.parentElement) {
				this.renderBubbleMessage(e);
				return;
			}
			let r = this.bubbleMessages[(e % this.bubbleMessages.length + this.bubbleMessages.length) % this.bubbleMessages.length], i = n.cloneNode(!0), a = i.querySelector("[data-bytedesk-bubble-role=\"icon\"]"), o = i.querySelector("[data-bytedesk-bubble-role=\"title\"]"), s = i.querySelector("[data-bytedesk-bubble-role=\"subtitle\"]");
			a && (a.textContent = r.icon || ""), o && (o.textContent = r.title || ""), s && (s.textContent = r.subtitle || ""), i.style.position = "absolute", i.style.left = "0", i.style.top = "0", i.style.width = "100%", i.style.transform = "translateY(100%)", i.style.opacity = "1", i.style.transition = "transform 0.3s ease", n.style.transition = "transform 0.3s ease";
			let c = n.offsetHeight;
			n.parentElement.appendChild(i);
			let l = i.offsetHeight;
			this.syncBubbleViewportHeight(c, !1), this.bubblePendingMessageElement = i, window.requestAnimationFrame(() => {
				this.syncBubbleViewportHeight(l, !0), n.style.transform = "translateY(-100%)", i.style.transform = "translateY(0)";
			}), this.bubbleMessageTransitionTimer = window.setTimeout(() => {
				this.renderBubbleMessage(e), n.style.transition = "", n.style.transform = "translateY(0)", n.style.opacity = "1", this.syncBubbleViewportHeight(l, !1), this.cleanupPendingBubbleMessage(), this.bubbleMessageTransitionTimer = null;
			}, 320);
			return;
		}
		let r = this.bubbleMessageContentElement?.offsetHeight ?? 0;
		this.syncBubbleViewportHeight(r, !1), t.style.opacity = "0", t.style.transform = "translateY(6px)", this.bubbleMessageTransitionTimer = window.setTimeout(() => {
			this.renderBubbleMessage(e);
			let n = this.bubbleMessageContentElement?.offsetHeight ?? r;
			this.syncBubbleViewportHeight(n, !0), t.style.opacity = "1", t.style.transform = "translateY(0)", this.bubbleMessageTransitionTimer = null;
		}, 180);
	}
	stopBubbleMessageRotation() {
		this.bubbleMessageTimer !== null && (window.clearInterval(this.bubbleMessageTimer), this.bubbleMessageTimer = null), this.setBubbleTickerRunning(!1);
	}
	startBubbleMessageRotation() {
		if (this.stopBubbleMessageRotation(), this.config.bubbleConfig?.autoRotate === !1 || this.bubbleMessages.length <= 1) return;
		if (this.getBubbleSwitchMode() === "ticker") {
			this.bubbleTickerTrackElement || this.initBubbleTicker(this.bubble?.messageElement || this.bubbleMessageViewportElement?.parentElement), this.setBubbleTickerRunning(!0);
			return;
		}
		let e = Number(this.config.bubbleConfig?.rotateInterval || 3e3), t = Number.isFinite(e) ? Math.max(1e3, e) : 3e3;
		this.bubbleMessageTimer = window.setInterval(() => {
			let e = this.bubble?.messageElement;
			e instanceof HTMLElement && e.style.display !== "none" && this.transitionBubbleMessage(this.bubbleMessageIndex + 1);
		}, t);
	}
	createBubble() {
		if (this.bubble && document.body.contains(this.bubble)) {
			N.debug("createBubble: 气泡已存在，不重复创建");
			return;
		}
		this.bubble && !document.body.contains(this.bubble) && (N.debug("createBubble: 清理已存在的 bubble 引用"), this.bubble = null), this.bubbleContainer && !document.body.contains(this.bubbleContainer) && (N.debug("createBubble: 清理已存在的 bubbleContainer 引用"), this.bubbleContainer = null), this.buttonElements = [];
		let e = document.createElement("div");
		e.style.cssText = `
      position: fixed;
      ${this.config.placement === "bottom-left" ? "left" : "right"}: ${this.config.marginSide}px;
      bottom: ${this.config.marginBottom}px;
      display: flex;
      flex-direction: column;
      align-items: ${this.config.placement === "bottom-left" ? "flex-start" : "flex-end"};
      gap: 10px;
      z-index: 9999;
    `;
		let t = null;
		if (this.config.bubbleConfig?.show) {
			let n = this.getBubbleSwitchMode() === "ticker";
			t = document.createElement("div"), t.style.cssText = `
        background: ${n ? "transparent" : this.config.theme?.mode === "dark" ? "#1f2937" : "white"};
        color: ${this.config.theme?.mode === "dark" ? "#e5e7eb" : "#1f2937"};
        padding: ${n ? "0" : "12px 16px"};
        border-radius: ${n ? "0" : "8px"};
        box-shadow: ${n ? "none" : "0 2px 12px rgba(0, 0, 0, 0.1)"};
        max-width: ${n ? "none" : "220px"};
        margin-bottom: 8px;
        opacity: 0;
        transform: translateY(10px);
        transition: opacity 0.22s ease, transform 0.22s ease;
        position: relative;
      `;
			let r = document.createElement("div");
			r.style.cssText = "\n        position: relative;\n        overflow: hidden;\n      ";
			let { messageContent: i, iconSpan: a, title: o, subtitle: s } = this.buildBubbleMessageContentNode({
				icon: this.config.bubbleConfig?.icon,
				title: this.config.bubbleConfig?.title,
				subtitle: this.config.bubbleConfig?.subtitle
			});
			if (n || r.appendChild(i), t.appendChild(r), !n) {
				let e = document.createElement("div");
				e.style.cssText = `
          position: absolute;
          bottom: -6px;
          ${this.config.placement === "bottom-left" ? "left: 24px" : "right: 24px"};
          width: 12px;
          height: 12px;
          background: ${this.config.theme?.mode === "dark" ? "#1f2937" : "white"};
          transform: rotate(45deg);
          box-shadow: 2px 2px 4px rgba(0, 0, 0, 0.1);
        `;
				let n = document.createElement("div");
				n.style.cssText = `
          position: absolute;
          bottom: 0;
          ${this.config.placement === "bottom-left" ? "left: 18px" : "right: 18px"};
          width: 24px;
          height: 12px;
          background: ${this.config.theme?.mode === "dark" ? "#1f2937" : "white"};
        `, t.appendChild(e), t.appendChild(n);
			}
			e.appendChild(t), this.bubbleMessages = this.getBubbleMessages(), this.bubbleMessageViewportElement = r, this.bubbleMessageContentElement = i, this.bubbleIconElement = a, this.bubbleTitleElement = o, this.bubbleSubtitleElement = s, this.bubbleMessageIndex = 0, this.getBubbleSwitchMode() === "ticker" ? this.initBubbleTicker(t) : this.renderBubbleMessage(0), t.addEventListener("mouseenter", () => {
				this.stopBubbleMessageRotation();
			}), t.addEventListener("mouseleave", () => {
				this.startBubbleMessageRotation();
			}), setTimeout(() => {
				t && (t.style.opacity = "1", t.style.transform = "translateY(0)", this.startBubbleMessageRotation());
			}, 500);
		}
		let n = this.getEffectiveButtonConfigs(), r = document.createElement("div"), i = this.isMultiButtonLayout(n), a = this.config.theme?.mode === "dark", o = a ? "#3B82F6" : "#0066FF", s = this.config.theme?.backgroundColor || o;
		if (r.style.cssText = `
      display: flex;
      flex-direction: column;
      align-items: ${this.config.placement === "bottom-left" ? "flex-start" : "flex-end"};
      gap: ${i ? "0" : "10px"};
      background: ${i ? s : "transparent"};
      border-radius: ${i ? "18px" : "0"};
      overflow: ${i ? "hidden" : "visible"};
      box-shadow: ${i ? `0 10px 28px rgba(0, 0, 0, ${a ? "0.32" : "0.16"})` : "none"};
    `, n.forEach((e, a) => {
			let o = this.createButtonElement(e, t, {
				isMultiLayout: i,
				isLastButton: a === n.length - 1
			});
			this.buttonElements.push(o), a === 0 && (this.bubble = o), r.appendChild(o);
		}), this.renderUnreadBadge(), e.appendChild(r), this.config.draggable && this.buttonElements.length > 0) {
			let t = 0, n = 0, r = 0, i = 0;
			this.buttonElements.forEach((a) => {
				a.addEventListener("mousedown", (a) => {
					a.button === 0 && (this.isDragging = !0, this.dragDidMove = !1, t = a.clientX, n = a.clientY, r = e.offsetLeft, i = e.offsetTop, e.style.transition = "none");
				});
			}), document.addEventListener("mousemove", (a) => {
				if (!this.isDragging) return;
				a.preventDefault();
				let o = a.clientX - t, s = a.clientY - n;
				(Math.abs(o) > 5 || Math.abs(s) > 5) && (this.dragDidMove = !0);
				let c = r + o, l = i + s, u = window.innerHeight - e.offsetHeight;
				c <= window.innerWidth / 2 ? (e.style.left = `${Math.max(0, c)}px`, e.style.right = "auto", e.style.alignItems = "flex-start", this.config.placement = "bottom-left") : (e.style.right = `${Math.max(0, window.innerWidth - c - e.offsetWidth)}px`, e.style.left = "auto", e.style.alignItems = "flex-end", this.config.placement = "bottom-right"), e.style.bottom = `${Math.min(Math.max(0, window.innerHeight - l - e.offsetHeight), u)}px`;
			}), document.addEventListener("mouseup", () => {
				this.isDragging && (this.isDragging = !1, e.style.transition = "all 0.3s ease", this.config.marginSide = parseInt(this.config.placement === "bottom-left" ? e.style.left : e.style.right) || 20, this.config.marginBottom = parseInt(e.style.bottom || "20"));
			});
		}
		document.body.appendChild(e), this.bubbleContainer = e, document.addEventListener("click", () => {
			this.hideContextMenu();
		});
	}
	createChatWindow() {
		let e = this.getWindowParent();
		if (!e) {
			N.error("Inline mode: container not found");
			return;
		}
		if (this.window && this.isElementAttached(this.window)) {
			N.debug("createChatWindow: 聊天窗口已存在，不重复创建");
			return;
		}
		this.window && !this.isElementAttached(this.window) && (N.debug("createChatWindow: 清理已存在的 window 引用"), this.window = null), this.window = document.createElement("div");
		let t = window.innerWidth <= 768, n = window.innerWidth, r = window.innerHeight, i = Math.min(this.config.window?.width || n * .9, n * .9), a = Math.min(this.config.window?.height || r * .9, r * .9);
		if (this.isInlineMode()) if (this.isInlineFixedRightMode()) {
			let e = this.getInlineFixedRightWidth(), t = this.getInlineFixedRightTopOffset(), n = this.getInlineFixedRightBottomOffset();
			this.window.style.cssText = `
          position: fixed;
          top: ${t}px;
          right: 0;
          bottom: ${n}px;
          width: ${e}px;
          height: auto;
          min-height: 100vh;
          display: none;
          overflow: hidden;
          box-sizing: border-box;
          border-radius: 0;
          box-shadow: -8px 0 24px rgba(15, 23, 42, 0.08);
          z-index: ${this.config.inlineConfig?.zIndex || 1e4};
        `;
		} else this.window.style.cssText = `
          position: relative;
          width: 100%;
          height: 100%;
          min-height: ${this.config.window?.height || 400}px;
          display: none;
          overflow: hidden;
          box-sizing: border-box;
          border-radius: 0;
          box-shadow: none;
          z-index: auto;
        `;
		else t ? this.window.style.cssText = `
        position: fixed;
        left: 0;
        bottom: 0;
        width: 100%;
        height: 100vh;
        height: 100dvh;
        display: none;
        z-index: 10000;
        border-top-left-radius: 12px;
        border-top-right-radius: 12px;
        overflow: hidden;
        box-sizing: border-box;
        padding-top: env(safe-area-inset-top);
        padding-bottom: env(safe-area-inset-bottom);
        transition: all ${this.config.animation?.duration}ms ${this.config.animation?.type};
      ` : this.window.style.cssText = `
        position: fixed;
        ${this.config.placement === "bottom-right" ? "right" : "left"}: ${this.config.marginSide}px;
        bottom: ${this.config.marginBottom}px;
        width: ${i}px;
        height: ${a}px;
        border-radius: 12px;
        box-shadow: 0 4px 24px rgba(0, 0, 0, 0.15);
        display: none;
        overflow: hidden;
        z-index: 10000;
        transition: all ${this.config.animation?.duration}ms ${this.config.animation?.type};
      `;
		let o = document.createElement("div");
		o.style.cssText = `
      width: 100%;
      height: 100%;
      overflow: hidden;
      position: relative;
      display: flex;
      flex-direction: column;
      background: ${this.config.theme?.mode === "dark" ? "#111827" : "#ffffff"};
    `;
		let s = this.createEmbedNavBar();
		o.appendChild(s);
		let c = !!this.config.embedUrl;
		(this.isEmbedMode || this.isInlineMode() && c) && this.embedNavBar && (this.embedNavBar.style.display = "flex", this.isEmbedMode = !0);
		let l = document.createElement("iframe");
		l.setAttribute("allow", "microphone *; camera *; autoplay *; clipboard-write *"), l.style.cssText = "\n      width: 100%;\n      flex: 1;\n      border: none;\n      display: block;\n      vertical-align: bottom;\n    ", l.src = this.config.embedUrl || this.generateChatUrl(), this.config.embedUrl = void 0, N.debug("iframe.src: ", l.src), o.appendChild(l), this.window.appendChild(o), e.appendChild(this.window);
	}
	createEmbedNavBar() {
		let e = this.config.theme?.mode === "dark", t = e ? "#1e293b" : "#f8fafc", n = e ? "rgba(255,255,255,0.1)" : "rgba(15,23,42,0.08)", r = e ? "#e2e8f0" : "#334155", i = e ? "rgba(255,255,255,0.1)" : "rgba(15,23,42,0.06)", a = document.createElement("div");
		a.setAttribute("data-bytedesk-embed-nav", "true");
		let o = this.config.draggable !== !1;
		if (a.style.cssText = `
      display: none;
      align-items: center;
      gap: 4px;
      width: 100%;
      height: 40px;
      padding: 0 8px;
      background: ${t};
      border-bottom: 1px solid ${n};
      box-sizing: border-box;
      flex-shrink: 0;
      user-select: none;
      cursor: ${o ? "grab" : "default"};
    `, this.embedNavBar = a, o) {
			let e = null;
			a.addEventListener("mousedown", (t) => {
				if (t.target?.closest("button")) return;
				this.handleWindowDragStart(t.screenX, t.screenY), a.style.cursor = "grabbing";
				let n = (t) => {
					e === null && (e = requestAnimationFrame(() => {
						e = null, this.handleWindowDragMove(t.screenX, t.screenY);
					}));
				}, r = () => {
					e !== null && (cancelAnimationFrame(e), e = null), document.removeEventListener("mousemove", n), document.removeEventListener("mouseup", r), a.style.cursor = "grab", this.handleWindowDragEnd();
				};
				document.addEventListener("mousemove", n), document.addEventListener("mouseup", r);
			}), a.addEventListener("touchstart", (e) => {
				if (e.target?.closest("button")) return;
				let t = e.touches[0];
				if (!t) return;
				this.handleWindowDragStart(t.screenX, t.screenY);
				let n = (e) => {
					let t = e.touches[0];
					t && this.handleWindowDragMove(t.screenX, t.screenY);
				}, r = () => {
					document.removeEventListener("touchmove", n), document.removeEventListener("touchend", r), this.handleWindowDragEnd();
				};
				document.addEventListener("touchmove", n), document.addEventListener("touchend", r);
			});
		}
		let s = document.createElement("div");
		s.setAttribute("data-bytedesk-embed-url", "true"), s.style.cssText = `
      flex: 1;
      min-width: 0;
      padding: 0 8px;
      font-size: 12px;
      color: ${r};
      overflow: hidden;
      text-overflow: ellipsis;
      white-space: nowrap;
      text-align: left;
      line-height: 40px;
    `, a.appendChild(s);
		let c = this.createEmbedNavButton("↗", "在新标签页打开", i, "#94a3b8");
		c.addEventListener("click", () => {
			this.embedCurrentUrl && window.open(this.embedCurrentUrl, "_blank", "noopener,noreferrer");
		}), a.appendChild(c);
		let l = this.createEmbedNavButton("✕", "关闭窗口", i, "#94a3b8");
		return l.addEventListener("click", () => this.hideChat()), a.appendChild(l), a;
	}
	createEmbedNavButton(e, t, n, r) {
		let i = document.createElement("button");
		return i.type = "button", i.title = t, i.setAttribute("aria-label", t), i.textContent = e, i.style.cssText = `
      width: 32px;
      height: 32px;
      border: none;
      border-radius: 6px;
      background: transparent;
      color: ${r};
      font-size: 13px;
      cursor: pointer;
      display: flex;
      align-items: center;
      justify-content: center;
      flex-shrink: 0;
      padding: 0;
      line-height: 1;
      transition: background 0.15s, color 0.15s;
    `, i.addEventListener("mouseenter", () => {
			i.style.background = n, i.style.color = "#3b82f6";
		}), i.addEventListener("mouseleave", () => {
			i.style.background = "transparent", i.style.color = r;
		}), i;
	}
	updateEmbedUrlDisplay(e, t) {
		if (!this.embedNavBar) return;
		let n = this.embedNavBar.querySelector("[data-bytedesk-embed-url]");
		if (n) if (t) n.textContent = t;
		else try {
			let t = new URL(e);
			n.textContent = t.hostname + t.pathname;
		} catch {
			n.textContent = e;
		}
	}
	showEmbedNavBar(e, t) {
		this.isEmbedMode = !0, this.embedCurrentUrl = e, this.ensureEmbedNavBar(), this.embedNavBar && (this.embedNavBar.style.display = "flex"), this.updateEmbedUrlDisplay(e, t);
	}
	ensureEmbedNavBar() {
		if (this.embedNavBar && this.isElementAttached(this.embedNavBar)) return;
		let e = this.window?.querySelector("div");
		if (!e) return;
		let t = e.querySelector("[data-bytedesk-embed-nav]");
		if (t) {
			this.embedNavBar = t;
			return;
		}
		let n = this.createEmbedNavBar();
		e.insertBefore(n, e.firstChild), e.style.display = "flex", e.style.flexDirection = "column";
		let r = e.querySelector("iframe");
		r && (r.style.height = "", r.style.flex = "1");
	}
	hideEmbedNavBar() {
		this.isEmbedMode = !1, this.embedNavBar && (this.embedNavBar.style.display = "none");
	}
	getEnabledEmbeddedTabs() {
		let e = {
			help: !1,
			thread: !1,
			messages: !1,
			...this.config.tabsConfig || {}
		};
		return [
			"help",
			"thread",
			"messages"
		].filter((t) => !!e[t]);
	}
	getDefaultEmbeddedTab(e) {
		return e[0] || "messages";
	}
	getWindowControlVisibility() {
		return {
			centerMaximizeButton: !this.isInlineMode() && this.config.showCenterMaximizeButton !== !1,
			maximizeButton: this.config.showMaximizeButton === !0,
			minimizeButton: this.config.showMinimizeButton !== !1,
			closeButton: this.config.showCloseButton !== !1
		};
	}
	hasWindowControlUpdate(e) {
		return Object.prototype.hasOwnProperty.call(e, "showCenterMaximizeButton") || Object.prototype.hasOwnProperty.call(e, "showMaximizeButton") || Object.prototype.hasOwnProperty.call(e, "showMinimizeButton") || Object.prototype.hasOwnProperty.call(e, "showCloseButton");
	}
	postMessageToIframe(e) {
		let t = this.window?.querySelector("iframe"), n = t?.contentWindow;
		if (!n) return;
		let r = "*";
		try {
			let e = new URL(t.src, window.location.href);
			(e.protocol === "http:" || e.protocol === "https:") && (r = e.origin);
		} catch {}
		try {
			n.postMessage(e, r);
		} catch {}
	}
	syncWindowControlsToIframe() {
		this.postMessageToIframe({
			type: b,
			...this.getWindowControlVisibility()
		});
	}
	syncIframeCenterMaximizeState(e) {
		this.postMessageToIframe({
			type: a,
			maximized: e
		});
	}
	generateChatUrl(e = "") {
		N.debug("this.config: ", this.config, e);
		let t = new URLSearchParams();
		Object.entries(this.config.chatConfig || {}).forEach(([e, n]) => {
			if (n != null && String(n).trim() !== "") if (e === "debug" && n === !0) t.append("debug", "1");
			else if (e === "draft" && n === !0) t.append("draft", "1");
			else if (e === "loadHistory" && n === !0) t.append("loadHistory", "1");
			else if (e === "tags") try {
				let e = Array.isArray(n) ? n.join(",") : String(n), r = L(e);
				r.length > 0 && t.append(I, r.join(","));
			} catch (e) {
				N.error("Invalid routing tags parameter:", e);
			}
			else if (e === "goodsInfo" || e === "orderInfo") try {
				typeof n == "string" ? t.append(e, n) : t.append(e, JSON.stringify(n));
			} catch (t) {
				N.error(`Error processing ${e}:`, t);
			}
			else if (e === "extra") try {
				let r = typeof n == "string" ? JSON.parse(n) : n;
				r.goodsInfo && delete r.goodsInfo, r.orderInfo && delete r.orderInfo, Object.keys(r).length > 0 && t.append(e, JSON.stringify(r));
			} catch (e) {
				N.error("Error processing extra parameter:", e);
			}
			else e !== "debug" && e !== "draft" && e !== "loadHistory" && t.append(e, String(n));
		});
		let n = F(this.config.browseConfig);
		n && t.append("browse", n), Object.entries(this.config.theme || {}).forEach(([e, n]) => {
			t.append(e, String(n));
		}), t.append("lang", this.config.locale || "zh-cn"), this.config.draggable !== !1 && !this.isInlineMode() && t.append("draggable", "1");
		let r = this.config.mode === "inline" ? "inline" : "floating";
		t.append(A, r);
		let i = this.config.showToggleViewModeButton === !0;
		t.append(k, i ? "1" : "0");
		let a = this.config.showHistoryButton === !0;
		t.append(E, a ? "1" : "0");
		let o = this.getWindowControlVisibility();
		t.append(w, o.centerMaximizeButton ? "1" : "0"), t.append(D, o.maximizeButton ? "1" : "0"), t.append(O, o.minimizeButton ? "1" : "0"), t.append(T, o.closeButton ? "1" : "0");
		let s = this.getEnabledEmbeddedTabs(), c = e && s.includes(e) ? e : this.getDefaultEmbeddedTab(s);
		t.append("tab", c), s.length > 1 && t.append("tabs", s.join(","));
		let l = `${this.getChatPageBaseUrl(s.length > 1 ? "home" : c)}?${t.toString()}`;
		return N.debug("chat url: ", l), l;
	}
	normalizePath(e, t = "/chat") {
		let n = (e || "").trim();
		return n ? n.startsWith("/") ? n : `/${n}` : t;
	}
	getChatPageBaseUrl(e = "messages") {
		let t = this.normalizePath(this.getChatPathByTab(e), "/chat"), n = (this.config.htmlUrl || "").trim(), r = n.replace(/\/$/, "");
		if (!n) return t;
		if (r.match(/\/(chat(?:\/(?:thread|helpcenter))?|webrtc|call)\/?$/)) return r.replace(/\/(chat(?:\/(?:thread|helpcenter))?|webrtc|call)\/?$/, t);
		try {
			let e = new URL(n, window.location.origin);
			if (e.pathname && e.pathname !== "/") return r;
		} catch {
			if (r.startsWith("/")) return r;
		}
		return `${r}${t}`;
	}
	getChatPathByTab(e) {
		switch (e) {
			case "home": return "/chat/home";
			case "thread": return this.config.threadPath || "/chat/thread";
			case "help": return "/chat/helpcenter";
			default: return this.config.chatPath || "/chat";
		}
	}
	setupMessageListener() {
		this.clearMessageListener(), this.messageHandler = (e) => {
			switch (e.data.type) {
				case o:
					this.hideChat();
					break;
				case f:
					this.toggleMaximize();
					break;
				case m:
					this.minimizeWindow();
					break;
				case _:
					this.toggleCenterMaximize();
					break;
				case h:
					N.debug("RECEIVE_MESSAGE");
					break;
				case p:
					j("host-receive.web-sdk", {
						messageType: e.data.clickedMessageType,
						uid: e.data.uid,
						navigateToPath: e.data.navigateToPath
					}), this.config.onMessageBubbleClick?.({
						uid: e.data.uid,
						type: e.data.clickedMessageType,
						content: e.data.content,
						navigateToPath: e.data.navigateToPath,
						extra: e.data.extra,
						position: e.data.position,
						status: e.data.status
					});
					break;
				case c:
					N.debug("INVITE_VISITOR");
					break;
				case l:
					N.debug("INVITE_VISITOR_ACCEPT");
					break;
				case u:
					N.debug("INVITE_VISITOR_REJECT");
					break;
				case d:
					this.handleLocalStorageData(e);
					break;
				case C:
					this.handleWindowDragStart(e.data.screenX, e.data.screenY);
					break;
				case S:
					this.handleWindowDragMove(e.data.screenX, e.data.screenY);
					break;
				case x:
					this.handleWindowDragEnd();
					break;
				case v: this.handleToggleViewModeRequest();
			}
		}, window.addEventListener("message", this.messageHandler);
	}
	clearMessageListener() {
		this.messageHandler &&= (window.removeEventListener("message", this.messageHandler), null);
	}
	handleLocalStorageData(e) {
		let { uid: t, visitorUid: i } = e.data;
		N.debug("handleLocalStorageData 被调用", t, i, e.data);
		let a = localStorage.getItem(n), o = localStorage.getItem(r);
		if (a === t && o === i) {
			N.debug("handleLocalStorageData: 值相同，跳过设置");
			return;
		}
		localStorage.setItem(n, t), localStorage.setItem(r, i), N.debug("handleLocalStorageData: 已更新localStorage", {
			uid: t,
			visitorUid: i
		}), this.config.onVisitorInfo?.(t, i);
	}
	sendMessageToIframe(e) {
		let t = this.window?.querySelector("iframe");
		t && t.contentWindow && t.contentWindow.postMessage(e, "*");
	}
	syncHistoryButtonToIframe(e) {
		let t = this.window?.querySelector("iframe"), n = t?.contentWindow;
		if (!n) return;
		let r = "*";
		try {
			let e = new URL(t.src, window.location.href);
			(e.protocol === "http:" || e.protocol === "https:") && (r = e.origin);
		} catch {}
		try {
			n.postMessage({
				type: s,
				visible: e
			}, r);
		} catch {}
	}
	resetAnonymousVisitor() {
		localStorage.removeItem(n), localStorage.removeItem(r), this.sendMessageToIframe({ type: g });
	}
	showChat(e) {
		let t = e ? this.mergeConfig(e) : this.config, n = z(t), r = n !== z(this.config);
		if (this.pendingEmbedPolicyKey !== void 0 && n !== this.pendingEmbedPolicyKey && (++this.embedPolicyRevision, this.pendingEmbedPolicyKey = void 0), n !== this.allowedEmbedPolicyKey) {
			let i = r ? ++this.embedPolicyRevision : this.embedPolicyRevision;
			this.pendingEmbedPolicyKey = n, this.authorizeEmbed(t).then((t) => {
				i === this.embedPolicyRevision && (this.pendingEmbedPolicyKey = void 0, t && !this.isDestroyed && (this.allowedEmbedPolicyKey = n, this.showChat(e), r && this.embedInitStarted && !this.embedInitFinished && this.init()));
			});
			return;
		}
		if (this.isInlineMode()) {
			if (this.removeMinimizedBar(), e && (this.config = this.mergeConfig(e), this.window && this.detachChatWindowForRebuild()), this.window || this.createChatWindow(), this.window) {
				if (this.window.style.display = "block", this.config.forceRefresh) {
					let e = this.window.querySelector("iframe");
					e && (e.src = this.generateChatUrl());
				}
				this.setupResizeListener(), this.applyInlineFixedRightBodySpacing(), this.isVisible = !0, this.windowState = "normal";
			}
			this.config.onShowChat?.();
			return;
		}
		this.removeMinimizedBar();
		let i = this.isEmbedMode;
		if (e && (this.config = this.mergeConfig(e), this.window && this.detachChatWindowForRebuild()), this.window || this.createChatWindow(), i || this.hideEmbedNavBar(), this.window) {
			let e = window.innerWidth <= 768;
			if (this.window.style.display = "block", this.config.forceRefresh) {
				let e = this.window.querySelector("iframe");
				e && (e.src = this.generateChatUrl());
			}
			if (this.setupResizeListener(), e && this.window && (this.window.style.transform = "translateY(100%)", requestAnimationFrame(() => {
				this.window && (this.window.style.transform = "translateY(0)");
			})), this.isVisible = !0, this.windowState = "normal", this.bubble) {
				this.bubble.style.display = "none";
				let e = this.bubble.messageElement;
				e instanceof HTMLElement && (e.style.display = "none");
			}
		}
		this.hideInviteDialog(), this.config.onShowChat?.();
	}
	hideChat(e) {
		if (this.window) {
			if (this.cancelCenterMaximizeAnimation(), this.isInlineMode()) {
				this.window.style.display = "none", this.restoreInlineFixedRightBodySpacing(), this.isVisible = !1, this.hideEmbedNavBar(), this.config.onHideChat?.();
				return;
			}
			if (this.isCenterMaximized() && (this.restoreWindowFromCenterMaximized(this.window), this.windowState = "normal", this.removeCenterMaximizeOverlay(), this.syncIframeCenterMaximizeState(!1)), window.innerWidth <= 768 ? (this.window.style.transform = "translateY(100%)", setTimeout(() => {
				this.window && (this.window.style.display = "none");
			}, this.config.animation?.duration || 300)) : this.window.style.display = "none", this.isVisible = !1, this.hideEmbedNavBar(), e?.preserveFloatingUiHidden) this.hideDefaultFloatingUi();
			else if (this.buttonElements.length > 0) {
				this.removeMinimizedBar(), this.restoreDefaultFloatingUi(), this.applyConfiguredButtonVisibility();
				let e = this.bubble.messageElement;
				e instanceof HTMLElement && (e.style.display = this.config.bubbleConfig?.show === !1 ? "none" : "block");
			} else this.removeMinimizedBar(), this.restoreDefaultFloatingUi();
			this.config.onHideChat?.();
		}
	}
	showThread(e) {
		return this.showChat({
			...e,
			chatPath: this.normalizePath(e?.threadPath || this.config.threadPath, "/chat/thread")
		});
	}
	showWebrtc(e) {
		return this.showChat({
			...e,
			chatPath: this.normalizePath(e?.webrtcPath || this.config.webrtcPath, "/webrtc")
		});
	}
	showCall(e) {
		return this.showChat({
			...e,
			chatPath: this.normalizePath(e?.callPath || this.config.callPath, "/call")
		});
	}
	showRealtime(e) {
		return this.showChat({
			forceRefresh: !0,
			...e,
			chatPath: this.normalizePath(e?.realtimePath || this.config.realtimePath, "/webrtc/tts-realtime")
		});
	}
	showTicket(e) {
		return this.showChat({
			...e,
			chatPath: this.normalizePath(e?.ticketPath || this.config.ticketPath, "/ticket/history")
		});
	}
	showEmbed(e, t) {
		if (z(this.config) !== this.allowedEmbedPolicyKey) {
			let n = z(this.config), r = this.embedPolicyRevision;
			this.authorizeEmbed(this.config).then((i) => {
				i && !this.isDestroyed && r === this.embedPolicyRevision && n === z(this.config) && (this.allowedEmbedPolicyKey = n, this.showEmbed(e, t));
			});
			return;
		}
		if (this.isInlineMode()) {
			N.warn("showEmbed is not supported in inline mode");
			return;
		}
		if (this.removeMinimizedBar(), this.window && document.body.contains(this.window)) {
			let t = this.window.querySelector("iframe");
			t && (t.src = e);
		} else this.config.embedUrl = e;
		if (this.showChat(), this.window) {
			let t = this.window.querySelector("iframe");
			t && t.src !== e && (t.src = e);
		}
		this.showEmbedNavBar(e, t);
	}
	handleToggleViewModeRequest() {
		if (this.isDestroyed) {
			N.warn("BytedeskWeb 已销毁，跳过切换显示模式");
			return;
		}
		let e = this.isInlineMode() ? "floating" : "inline";
		if (N.info(`handleToggleViewModeRequest: ${this.config.mode || "floating"} -> ${e}`), this.config.handleViewModeSwitchInternally === !1 && typeof this.config.onToggleViewMode == "function") {
			this.config.onToggleViewMode(e);
			return;
		}
		this.setViewMode(e), this.config.onToggleViewMode?.(e);
	}
	toggleViewMode() {
		if (this.isDestroyed) {
			N.warn("BytedeskWeb 已销毁，跳过切换显示模式");
			return;
		}
		let e = this.isInlineMode() ? "floating" : "inline";
		N.info(`toggleViewMode: ${this.config.mode || "floating"} -> ${e}`), this.setViewMode(e), this.config.onConfigChange?.(this.config);
	}
	switchToFloatingMode() {
		this.isDestroyed || this.isFloatingMode() || (this.setViewMode("floating"), this.config.onConfigChange?.(this.config));
	}
	switchToInlineMode() {
		this.isDestroyed || this.isInlineMode() || (this.setViewMode("inline"), this.config.onConfigChange?.(this.config));
	}
	applyViewMode(e) {
		if (this.isDestroyed) {
			N.warn("BytedeskWeb 已销毁，跳过切换显示模式");
			return;
		}
		if (e !== "floating" && e !== "inline") {
			N.warn(`applyViewMode: 无效的显示模式 ${e}`);
			return;
		}
		N.info(`applyViewMode: ${this.config.mode || "floating"} -> ${e}`), this.setViewMode(e), this.config.onConfigChange?.(this.config);
	}
	setViewMode(e, t) {
		if (this.isDestroyed) {
			N.warn("BytedeskWeb 已销毁，跳过切换显示模式");
			return;
		}
		if (z(this.config) !== this.allowedEmbedPolicyKey) {
			let n = z(this.config), r = this.embedPolicyRevision;
			this.authorizeEmbed(this.config).then((i) => {
				i && !this.isDestroyed && r === this.embedPolicyRevision && n === z(this.config) && (this.allowedEmbedPolicyKey = n, this.setViewMode(e, t));
			});
			return;
		}
		let n = t?.mode ?? (this.isInlineMode() ? "inline" : "floating"), r = t ? t.inlineConfig : this.config.inlineConfig;
		e !== n && (this.canSwitchViewModeInPlace(e, n, r) ? this.switchViewMode(e) : this.rebuildForViewMode(e));
	}
	canSwitchViewModeInPlace(e, t, n = this.config.inlineConfig) {
		if (!this.window || !this.isElementAttached(this.window)) return !1;
		let r = t === "inline" && n?.mode !== "fixed-right", i = e === "inline" && this.config.inlineConfig?.mode === "container";
		return !r && !i;
	}
	switchViewMode(e) {
		let t = this.window;
		if (!t) return;
		let n = t.getBoundingClientRect();
		this.cancelCenterMaximizeAnimation();
		let r = this.isVisible;
		this.isCenterMaximized() && e === "inline" && (this.restoreWindowFromCenterMaximized(t), this.windowState = "normal", this.removeCenterMaximizeOverlay(), this.syncIframeCenterMaximizeState(!1)), t.style.transition = "none", e === "inline" ? this.teardownFloatingUi() : (this.restoreInlineFixedRightBodySpacing(), this.removeMinimizedBar(), this.createBubble(), this.createInviteDialog()), this.config.mode = e, e === "inline" && !this.config.inlineConfig && (this.config.inlineConfig = {
			autoShow: !0,
			mode: "fixed-right",
			width: 420
		}), P(this.config), this.updateChatWindowLayout(), this.clearResizeSubscriptions(), this.setupResizeListener(), e === "inline" ? this.applyInlineFixedRightBodySpacing() : this.restoreInlineFixedRightBodySpacing(), t.style.display = "block", this.isVisible = !0, this.windowState = "normal", this.hideButtonPreview(), e === "floating" && this.hideDefaultFloatingUi(), this.syncIframeViewMode(e), this.syncWindowControlsToIframe(), this.animateWindowTransition(n, t), r || this.config.onShowChat?.(), N.info(`switchViewMode: 原地切换完成，当前模式 ${e}`);
	}
	teardownFloatingUi() {
		this.stopBubbleMessageRotation(), this.stopBubbleMessageTransition(), this.destroyBubbleTicker(), this.bubbleMessageViewportElement = null, this.bubbleMessageContentElement = null, this.bubblePendingMessageElement = null, this.bubbleTickerTrackElement = null, this.bubbleTickerStyleElement = null, this.bubbleIconElement = null, this.bubbleTitleElement = null, this.bubbleSubtitleElement = null, this.bubbleMessages = [], this.bubbleMessageIndex = 0, this.bubbleContainer && document.body.contains(this.bubbleContainer) && document.body.removeChild(this.bubbleContainer), this.bubbleContainer = null, this.bubble = null, this.buttonElements = [], this.hideButtonPreview(), this.removeMinimizedBar(), this.inviteDialog && document.body.contains(this.inviteDialog) && document.body.removeChild(this.inviteDialog), this.inviteDialog = null;
	}
	syncIframeViewMode(e) {
		let t = this.window?.querySelector("iframe");
		if (t) {
			try {
				let n = t.contentWindow;
				if (n && n.location && n.location.origin === window.location.origin) {
					let t = new URL(n.location.href);
					t.searchParams.set(A, e), e === "inline" ? t.searchParams.delete("draggable") : this.config.draggable !== !1 && t.searchParams.set("draggable", "1"), n.history.replaceState(null, "", t.toString());
				}
			} catch {}
			t.contentWindow && t.contentWindow.postMessage({
				type: y,
				mode: e
			}, "*");
		}
	}
	animateWindowTransition(e, t) {
		if (this.config.animation?.enabled === !1) {
			this.restoreWindowTransition(t);
			return;
		}
		if (typeof window.matchMedia == "function" && window.matchMedia("(prefers-reduced-motion: reduce)").matches) {
			this.restoreWindowTransition(t);
			return;
		}
		let n = t.getBoundingClientRect(), r = e.left - n.left, i = e.top - n.top, a = n.width ? e.width / n.width : 1, o = n.height ? e.height / n.height : 1;
		if (Math.abs(r) < 1 && Math.abs(i) < 1 && Math.abs(a - 1) < .01 && Math.abs(o - 1) < .01) {
			this.restoreWindowTransition(t);
			return;
		}
		let s = this.config.animation?.duration ?? 200, c = this.config.animation?.type || "ease";
		t.style.transformOrigin = "top left", t.style.transform = `translate(${r}px, ${i}px) scale(${a}, ${o})`, t.style.opacity = "0.6", this.clearWindowTransitionHandler();
		let l = (e) => {
			e.target === t && e.propertyName === "transform" && (this.clearWindowTransitionHandler(), this.restoreWindowTransition(t));
		};
		this.windowTransitionHandler = l, t.addEventListener("transitionend", l), window.requestAnimationFrame(() => {
			t.style.transition = `transform ${s}ms ${c}, opacity ${s}ms ${c}`, t.style.transform = "none", t.style.opacity = "1";
		});
	}
	clearWindowTransitionHandler() {
		this.windowTransitionHandler && this.window && this.window.removeEventListener("transitionend", this.windowTransitionHandler), this.windowTransitionHandler = null;
	}
	restoreWindowTransition(e) {
		this.clearWindowTransitionHandler(), e.style.transition = `all ${this.config.animation?.duration || 300}ms ${this.config.animation?.type || "ease"}`, e.style.transform = "", e.style.opacity = "", e.style.transformOrigin = "";
	}
	rebuildForViewMode(e) {
		this.teardownFloatingUi(), this.window && this.detachChatWindowForRebuild(), this.embedNavBar = null, this.isEmbedMode = !1, this.isVisible = !1, this.windowState = "normal", this.restoreInlineFixedRightBodySpacing(), this.config.mode = e, e === "inline" && !this.config.inlineConfig && (this.config.inlineConfig = {
			autoShow: !0,
			mode: "fixed-right",
			width: 420
		}), this.config.chatConfig = {
			...this.config.chatConfig || {},
			loadHistory: !0
		}, P(this.config), this.isFloatingMode() ? (this.createBubble(), this.createInviteDialog(), this.showChat()) : (this.applyInlineFixedRightBodySpacing(), this.createChatWindow(), this.showChat());
	}
	minimizeWindow() {
		this.window && (this.isCenterMaximized() && (this.restoreWindowFromCenterMaximized(this.window), this.removeCenterMaximizeOverlay(), this.syncIframeCenterMaximizeState(!1)), this.windowState = "minimized", this.hideChat({ preserveFloatingUiHidden: !0 }), this.showMinimizedBar());
	}
	toggleMaximize() {
		this.window && window.open(this.generateChatUrl(), "_blank", "noopener,noreferrer");
	}
	isCenterMaximizedState() {
		return this.isCenterMaximized();
	}
	handleWindowDragStart(e, t) {
		if (!this.window || this.isWindowDragging || window.innerWidth <= 768 || this.isCenterMaximized() || this.isInlineMode()) return;
		let n = this.window.getBoundingClientRect();
		this.windowDragState = {
			startScreenX: e,
			startScreenY: t,
			startLeft: n.left,
			startTop: n.top
		}, this.isWindowDragging = !0, this.window.style.left = `${n.left}px`, this.window.style.top = `${n.top}px`, this.window.style.right = "auto", this.window.style.bottom = "auto", this.window.style.transition = "none";
	}
	handleWindowDragMove(e, t) {
		if (!this.window || !this.windowDragState) return;
		let n = e - this.windowDragState.startScreenX, r = t - this.windowDragState.startScreenY;
		this.window.style.left = `${this.windowDragState.startLeft + n}px`, this.window.style.top = `${this.windowDragState.startTop + r}px`;
	}
	handleWindowDragEnd = () => {
		this.isWindowDragging = !1, this.windowDragState = null, this.window && (this.window.style.transition = `all ${this.config.animation?.duration || 300}ms ${this.config.animation?.type || "ease"}`);
	};
	setupResizeListener() {
		this.clearResizeSubscriptions();
		let e = () => {
			!this.window || !this.isVisible || this.updateChatWindowLayout();
		};
		if (this.resizeHandler = () => {
			this.resizeDebounceTimer !== null && clearTimeout(this.resizeDebounceTimer), this.resizeDebounceTimer = window.setTimeout(e, 100);
		}, this.isInlineMode()) {
			let t = this.resolveContainer();
			!this.isInlineFixedRightMode() && t && typeof ResizeObserver < "u" ? (this.resizeObserver = new ResizeObserver(() => {
				e();
			}), this.resizeObserver.observe(t)) : window.addEventListener("resize", this.resizeHandler);
		} else window.addEventListener("resize", this.resizeHandler);
		e();
	}
	destroy() {
		this.isDestroyed = !0, this.stopBubbleMessageRotation(), this.stopBubbleMessageTransition(), this.destroyBubbleTicker(), this.bubbleMessageViewportElement = null, this.bubbleMessageContentElement = null, this.bubblePendingMessageElement = null, this.bubbleTickerTrackElement = null, this.bubbleTickerStyleElement = null, this.bubbleIconElement = null, this.bubbleTitleElement = null, this.bubbleSubtitleElement = null, this.bubbleMessages = [], this.bubbleMessageIndex = 0, this.bubbleContainer && document.body.contains(this.bubbleContainer) && document.body.removeChild(this.bubbleContainer), this.hideButtonPreview(), this.removeMinimizedBar(), this.bubbleContainer = null, this.bubble = null, this.buttonElements = [], this.embedNavBar = null, this.isEmbedMode = !1, this.exitCenterMaximizeForTeardown(), this.window &&= (this.detachElement(this.window), null), this.restoreInlineFixedRightBodySpacing(), this.clearMessageListener(), this.clearResizeSubscriptions(), this.clearWindowTransitionHandler(), this.loopTimer &&= (window.clearTimeout(this.loopTimer), null), this.inviteDialog && document.body.contains(this.inviteDialog) && (document.body.removeChild(this.inviteDialog), this.inviteDialog = null), this.contextMenu && document.body.contains(this.contextMenu) && (document.body.removeChild(this.contextMenu), this.contextMenu = null), this.hideTimeout &&= (clearTimeout(this.hideTimeout), null), this.selectionDebounceTimer &&= (clearTimeout(this.selectionDebounceTimer), null), this.handleWindowDragEnd(), this.destroyFeedbackFeature();
	}
	createInviteDialog() {
		if (!this.isFloatingMode()) return;
		if (this.inviteDialog && document.body.contains(this.inviteDialog)) {
			N.debug("createInviteDialog: 邀请框已存在，不重复创建");
			return;
		}
		this.inviteDialog && !document.body.contains(this.inviteDialog) && (N.debug("createInviteDialog: 清理已存在的 inviteDialog 引用"), this.inviteDialog = null);
		let e = this.config.theme?.mode === "dark";
		if (this.inviteDialog = document.createElement("div"), this.inviteDialog.style.cssText = `
      position: fixed;
      top: 50%;
      left: 50%;
      transform: translate(-50%, -50%);
      background: ${e ? "#1f2937" : "white"};
      padding: 20px;
      border-radius: 8px;
      box-shadow: 0 4px 24px rgba(0, 0, 0, ${e ? "0.3" : "0.15"});
      z-index: 10001;
      display: none;
      max-width: 300px;
      text-align: center;
    `, this.config.inviteConfig?.icon) {
			let t = document.createElement("div");
			t.style.cssText = `
        font-size: 32px;
        margin-bottom: 12px;
        color: ${e ? "#e5e7eb" : "#333"};
      `, t.textContent = this.config.inviteConfig.icon, this.inviteDialog.appendChild(t);
		}
		let t = document.createElement("div");
		t.style.cssText = `
      margin-bottom: 16px;
      color: ${e ? "#e5e7eb" : "#333"};
    `, t.textContent = this.config.inviteConfig?.text || "需要帮助吗？点击开始对话", this.inviteDialog.appendChild(t);
		let n = document.createElement("div");
		n.style.cssText = "\n      display: flex;\n      gap: 10px;\n      justify-content: center;\n    ";
		let r = document.createElement("button");
		r.textContent = this.config.inviteConfig?.acceptText || "开始对话";
		let i = this.config.theme?.backgroundColor || (e ? "#3B82F6" : "#0066FF");
		r.style.cssText = `
      padding: 8px 16px;
      background: ${i};
      color: white;
      border: none;
      border-radius: 4px;
      cursor: pointer;
    `, r.onclick = () => {
			this.hideInviteDialog(), this.showChat(), this.config.inviteConfig?.onAccept?.();
		};
		let a = document.createElement("button");
		a.textContent = this.config.inviteConfig?.rejectText || "稍后再说", a.style.cssText = `
      padding: 8px 16px;
      background: ${e ? "#374151" : "#f5f5f5"};
      color: ${e ? "#d1d5db" : "#666"};
      border: none;
      border-radius: 4px;
      cursor: pointer;
    `, a.onclick = () => {
			this.hideInviteDialog(), this.config.inviteConfig?.onReject?.(), this.handleInviteLoop();
		}, n.appendChild(r), n.appendChild(a), this.inviteDialog.appendChild(n), document.body.appendChild(this.inviteDialog);
	}
	showInviteDialog() {
		this.isFloatingMode() && this.inviteDialog && (this.inviteDialog.style.display = "block", this.config.inviteConfig?.onOpen?.());
	}
	hideInviteDialog() {
		N.debug("hideInviteDialog before"), this.inviteDialog && (this.inviteDialog.style.display = "none", this.config.inviteConfig?.onClose?.(), N.debug("hideInviteDialog after"));
	}
	handleInviteLoop() {
		let { loop: e, loopDelay: t = 3e3, loopCount: n = Infinity } = this.config.inviteConfig || {};
		!e || this.loopCount >= n - 1 || (this.loopTimer && window.clearTimeout(this.loopTimer), this.loopTimer = window.setTimeout(() => {
			this.loopCount++, this.showInviteDialog();
		}, t));
	}
	showButton() {
		if (!(this.isInlineMode() && this.config.inlineConfig?.showBubble !== !0)) {
			if (this.buttonElements.length > 0 && this.buttonElements.every((e) => e.style.display !== "none")) {
				N.debug("showButton: 按钮已经显示，无需重复显示");
				return;
			}
			this.buttonElements.length > 0 ? (this.buttonElements.forEach((e) => {
				e.style.display = "flex";
			}), N.debug("showButton: 按钮已显示")) : N.debug("showButton: bubble 不存在，需要先创建");
		}
	}
	hideButton() {
		this.isInlineMode() && this.config.inlineConfig?.showBubble !== !0 || this.buttonElements.length > 0 && this.buttonElements.forEach((e) => {
			e.style.display = "none";
		});
	}
	showBubble() {
		if (!(this.isInlineMode() && this.config.inlineConfig?.showBubble !== !0)) if (this.bubble) {
			let e = this.bubble.messageElement;
			if (e instanceof HTMLElement) {
				if (e.style.display !== "none" && e.style.opacity !== "0") {
					N.debug("showBubble: 气泡已经显示，无需重复显示");
					return;
				}
				e.style.display = "block", setTimeout(() => {
					e.style.opacity = "1", e.style.transform = "translateY(0)", this.startBubbleMessageRotation();
				}, 100), N.debug("showBubble: 气泡已显示");
			} else N.debug("showBubble: messageElement 不存在");
		} else N.debug("showBubble: bubble 不存在");
	}
	hideBubble() {
		if (!(this.isInlineMode() && this.config.inlineConfig?.showBubble !== !0) && this.bubble) {
			let e = this.bubble.messageElement;
			e instanceof HTMLElement && (this.stopBubbleMessageRotation(), this.stopBubbleMessageTransition(), e.style.opacity = "0", e.style.transform = "translateY(10px)", setTimeout(() => {
				e.style.display = "none";
			}, 300));
		}
	}
	createContextMenu() {
		this.contextMenu = document.createElement("div"), this.contextMenu.style.cssText = "\n      position: fixed;\n      background: white;\n      border-radius: 4px;\n      box-shadow: 0 2px 10px rgba(0,0,0,0.1);\n      padding: 4px 0;\n      display: none;\n      z-index: 10000;\n      min-width: 150px;\n    ";
		let e = [{
			text: "隐藏按钮和气泡",
			onClick: () => {
				this.hideButton(), this.hideBubble();
			}
		}, {
			text: "切换位置",
			onClick: () => {
				this.togglePlacement();
			}
		}];
		e.forEach((t, n) => {
			let r = document.createElement("div");
			if (r.style.cssText = "\n        padding: 8px 16px;\n        cursor: pointer;\n        color: #333;\n        font-size: 14px;\n        \n        &:hover {\n          background: #f5f5f5;\n        }\n      ", r.textContent = t.text, r.onclick = () => {
				t.onClick(), this.hideContextMenu();
			}, this.contextMenu && this.contextMenu.appendChild(r), n < e.length - 1) {
				let e = document.createElement("div");
				e.style.cssText = "\n          height: 1px;\n          background: #eee;\n          margin: 4px 0;\n        ", this.contextMenu && this.contextMenu.appendChild(e);
			}
		}), document.body.appendChild(this.contextMenu);
	}
	showContextMenu(e) {
		if (e.preventDefault(), this.contextMenu || this.createContextMenu(), this.contextMenu) {
			this.contextMenu.style.visibility = "hidden", this.contextMenu.style.display = "block";
			let t = this.contextMenu.offsetWidth, n = this.contextMenu.offsetHeight, r = e.clientX, i = e.clientY;
			r + t > window.innerWidth && (r -= t), i + n > window.innerHeight && (i -= n), r = Math.max(0, r), i = Math.max(0, i), this.contextMenu.style.left = `${r}px`, this.contextMenu.style.top = `${i}px`, this.contextMenu.style.visibility = "visible";
		}
	}
	hideContextMenu() {
		this.contextMenu && (this.contextMenu.style.display = "none");
	}
	togglePlacement() {
		if (!this.bubble) return;
		this.config.placement = this.config.placement === "bottom-left" ? "bottom-right" : "bottom-left";
		let e = this.bubble.parentElement;
		e && (e.style.left = this.config.placement === "bottom-left" ? `${this.config.marginSide}px` : "auto", e.style.right = this.config.placement === "bottom-right" ? `${this.config.marginSide}px` : "auto", e.style.alignItems = this.config.placement === "bottom-left" ? "flex-start" : "flex-end", this.window && this.isVisible && (this.window.style.left = this.config.placement === "bottom-left" ? `${this.config.marginSide}px` : "auto", this.window.style.right = this.config.placement === "bottom-right" ? `${this.config.marginSide}px` : "auto"), this.config.onConfigChange?.({ placement: this.config.placement }));
	}
	initFeedbackFeature() {
		if (N.debug("BytedeskWeb: 初始化文档反馈功能开始"), N.debug("BytedeskWeb: feedbackConfig:", this.config.feedbackConfig), N.debug("BytedeskWeb: feedbackConfig.enabled:", this.config.feedbackConfig?.enabled), !this.config.feedbackConfig?.enabled) {
			N.debug("BytedeskWeb: 文档反馈功能未启用，退出初始化");
			return;
		}
		(this.feedbackTooltip || this.feedbackDialog) && (N.debug("BytedeskWeb: 反馈功能已存在，先销毁再重新创建"), this.destroyFeedbackFeature()), this.config.feedbackConfig.trigger === "selection" || this.config.feedbackConfig.trigger === "both" ? (N.debug("BytedeskWeb: 触发器匹配，设置文本选择监听器"), N.debug("BytedeskWeb: 触发器类型:", this.config.feedbackConfig.trigger), this.setupTextSelectionListener()) : (N.debug("BytedeskWeb: 触发器不匹配，跳过文本选择监听器"), N.debug("BytedeskWeb: 触发器类型:", this.config.feedbackConfig.trigger)), N.debug("BytedeskWeb: 开始创建反馈提示框"), this.createFeedbackTooltip(), N.debug("BytedeskWeb: 开始创建反馈对话框"), this.createFeedbackDialog(), N.debug("BytedeskWeb: 文档反馈功能初始化完成"), N.debug("BytedeskWeb: 反馈提示框存在:", !!this.feedbackTooltip), N.debug("BytedeskWeb: 反馈对话框存在:", !!this.feedbackDialog);
	}
	setupTextSelectionListener() {
		N.debug("BytedeskWeb: 设置文本选择监听器"), document.addEventListener("mouseup", (e) => {
			this.lastMouseEvent = e, N.debug("BytedeskWeb: mouseup事件触发", e), this.handleTextSelectionWithDebounce(e);
		}, {
			capture: !0,
			passive: !0
		}), document.addEventListener("selectionchange", () => {
			if (!this.lastMouseEvent) {
				N.debug("BytedeskWeb: selectionchange事件触发（无鼠标事件）");
				let e = new MouseEvent("mouseup", {
					clientX: window.innerWidth / 2,
					clientY: window.innerHeight / 2
				});
				this.handleTextSelectionWithDebounce(e);
			}
		}), document.addEventListener("keyup", (e) => {
			(e.shiftKey || e.ctrlKey || e.metaKey) && (N.debug("BytedeskWeb: keyup事件触发（带修饰键）", e), this.handleTextSelectionWithDebounce(e));
		}, {
			capture: !0,
			passive: !0
		}), document.addEventListener("click", (e) => {
			e.target?.closest("[data-bytedesk-feedback]") || this.hideFeedbackTooltip();
		}), N.debug("BytedeskWeb: 文本选择监听器设置完成");
	}
	handleTextSelectionWithDebounce(e) {
		this.config.isDebug && N.debug("BytedeskWeb: handleTextSelectionWithDebounce被调用 - 防抖机制生效"), this.selectionDebounceTimer && (clearTimeout(this.selectionDebounceTimer), this.config.isDebug && N.debug("BytedeskWeb: 清除之前的防抖定时器")), this.selectionDebounceTimer = setTimeout(() => {
			this.config.isDebug && N.debug("BytedeskWeb: 防抖延迟结束，开始处理文本选择"), this.handleTextSelection(e);
		}, 200);
	}
	handleTextSelection(e) {
		this.config.isDebug && N.debug("BytedeskWeb: handleTextSelection被调用");
		let t = window.getSelection();
		if (this.config.isDebug && (N.debug("BytedeskWeb: window.getSelection()结果:", t), N.debug("BytedeskWeb: selection.rangeCount:", t?.rangeCount)), !t || t.rangeCount === 0) {
			this.config.isDebug && N.debug("BytedeskWeb: 没有选择或范围为0，隐藏提示"), this.hideFeedbackTooltip();
			return;
		}
		let n = t.toString().trim();
		if (this.config.isDebug && (N.debug("BytedeskWeb: 检测到文本选择:", `"${n}"`), N.debug("BytedeskWeb: 选中文本长度:", n.length)), n === this.lastSelectionText && this.isTooltipVisible) {
			this.config.isDebug && N.debug("BytedeskWeb: 文本选择未变化且提示框已显示，跳过处理");
			return;
		}
		if (n.length === 0) {
			this.config.isDebug && N.debug("BytedeskWeb: 选中文本为空，隐藏提示"), this.hideFeedbackTooltip();
			return;
		}
		if (n.length < 3) {
			this.config.isDebug && N.debug("BytedeskWeb: 选中文本太短，忽略:", `"${n}"`), this.hideFeedbackTooltip();
			return;
		}
		this.selectedText = n, this.lastSelectionText = n;
		try {
			let e = t.getRangeAt(0);
			this.lastSelectionRect = e.getBoundingClientRect(), this.config.isDebug && N.debug("BytedeskWeb: 存储选中文本位置:", this.lastSelectionRect);
		} catch (e) {
			this.config.isDebug && N.warn("BytedeskWeb: 获取选中文本位置失败:", e), this.lastSelectionRect = null;
		}
		this.config.isDebug && N.debug("BytedeskWeb: 设置selectedText为:", `"${n}"`), this.config.feedbackConfig?.showOnSelection ? (this.config.isDebug && N.debug("BytedeskWeb: 配置允许显示选择提示，调用showFeedbackTooltip"), this.showFeedbackTooltip(this.lastMouseEvent || void 0)) : this.config.isDebug && (N.debug("BytedeskWeb: 配置不允许显示选择提示"), N.debug("BytedeskWeb: feedbackConfig.showOnSelection:", this.config.feedbackConfig?.showOnSelection));
	}
	createFeedbackTooltip() {
		if (this.config.isDebug && N.debug("BytedeskWeb: createFeedbackTooltip被调用"), this.feedbackTooltip && document.body.contains(this.feedbackTooltip)) {
			this.config.isDebug && N.debug("BytedeskWeb: 反馈提示框已存在且在DOM中，跳过创建");
			return;
		}
		this.feedbackTooltip && !document.body.contains(this.feedbackTooltip) && (this.config.isDebug && N.debug("BytedeskWeb: 提示框变量存在但不在DOM中，重置变量"), this.feedbackTooltip = null), this.feedbackTooltip = document.createElement("div"), this.feedbackTooltip.setAttribute("data-bytedesk-feedback", "tooltip"), this.feedbackTooltip.style.cssText = "\n      position: fixed;\n      background: transparent;\n      padding: 0;\n      border-radius: 6px;\n      font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', 'Roboto', sans-serif;\n      z-index: 999999;\n      user-select: none;\n      opacity: 0;\n      transition: opacity 0.2s ease;\n      display: none;\n      white-space: nowrap;\n    ";
		let e = this.config.feedbackConfig?.askAiText || "问AI", t = this.config.feedbackConfig?.selectionText || "文档反馈", n = document.createElement("div");
		n.style.cssText = "\n      display: inline-flex;\n      gap: 6px;\n      align-items: center;\n      background: transparent;\n    ";
		let r = document.createElement("button");
		r.type = "button", r.setAttribute("data-bytedesk-feedback-action", "ask-ai"), r.style.cssText = "\n      padding: 7px 14px;\n      background: #2e88ff;\n      color: white;\n      border: none;\n      border-radius: 6px;\n      font-size: 13px;\n      font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', 'Roboto', sans-serif;\n      cursor: pointer;\n      white-space: nowrap;\n      box-shadow: 0 4px 12px rgba(0, 0, 0, 0.15);\n      transition: background 0.15s ease;\n    ", r.innerHTML = `<span style="margin-right: 3px;">🤖</span>${e}`, r.addEventListener("mouseenter", () => {
			r.style.background = "#1a6de0";
		}), r.addEventListener("mouseleave", () => {
			r.style.background = "#2e88ff";
		});
		let i = document.createElement("button");
		i.type = "button", i.setAttribute("data-bytedesk-feedback-action", "feedback"), i.style.cssText = "\n      padding: 7px 14px;\n      background: #2e88ff;\n      color: white;\n      border: none;\n      border-radius: 6px;\n      font-size: 13px;\n      font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', 'Roboto', sans-serif;\n      cursor: pointer;\n      white-space: nowrap;\n      box-shadow: 0 4px 12px rgba(0, 0, 0, 0.15);\n      transition: background 0.15s ease;\n    ", i.innerHTML = `<span style="margin-right: 3px;">📝</span>${t}`, i.addEventListener("mouseenter", () => {
			i.style.background = "#1a6de0";
		}), i.addEventListener("mouseleave", () => {
			i.style.background = "#2e88ff";
		}), r.addEventListener("click", (e) => {
			e.stopPropagation(), e.preventDefault(), this.config.isDebug && N.debug("BytedeskWeb: \"问AI\"按钮被点击，选中文字:", this.selectedText);
			let t = this.selectedText;
			this.hideFeedbackTooltip(), this.config.feedbackConfig?.onAskAi ? this.config.feedbackConfig.onAskAi(t) : this.showChatAndSendText(t);
		}), i.addEventListener("click", async (e) => {
			this.config.isDebug && (N.debug("BytedeskWeb: 反馈提示框被点击"), N.debug("BytedeskWeb: 点击时选中文字:", this.selectedText)), e.stopPropagation(), e.preventDefault();
			try {
				await this.showFeedbackDialog(), this.config.isDebug && N.debug("BytedeskWeb: 对话框显示完成，现在隐藏提示框"), this.hideFeedbackTooltip();
			} catch (e) {
				this.config.isDebug && N.error("BytedeskWeb: 显示对话框时出错:", e);
			}
		}), n.appendChild(r), n.appendChild(i), this.feedbackTooltip.innerHTML = "", this.feedbackTooltip.appendChild(n), document.body.appendChild(this.feedbackTooltip), this.config.isDebug && (N.debug("BytedeskWeb: 反馈提示框已创建并添加到页面（含\"问AI\"和\"文档反馈\"按钮）"), N.debug("BytedeskWeb: 提示框元素:", this.feedbackTooltip));
	}
	showFeedbackTooltip(e) {
		this.config.isDebug && (N.debug("BytedeskWeb: showFeedbackTooltip被调用"), N.debug("BytedeskWeb: feedbackTooltip存在:", !!this.feedbackTooltip), N.debug("BytedeskWeb: selectedText存在:", !!this.selectedText));
		let t = this.feedbackTooltip && document.body.contains(this.feedbackTooltip);
		if (this.config.isDebug && N.debug("BytedeskWeb: feedbackTooltip在DOM中:", t), (!this.feedbackTooltip || !t) && (this.config.isDebug && N.debug("BytedeskWeb: 提示框不存在或已从DOM中移除，重新创建"), this.createFeedbackTooltip()), !this.feedbackTooltip || !this.selectedText) {
			this.config.isDebug && N.debug("BytedeskWeb: 提示框或选中文本不存在，退出显示");
			return;
		}
		let n = window.getSelection();
		if (!n || n.rangeCount === 0) {
			this.config.isDebug && N.debug("BytedeskWeb: 无有效选择，无法计算位置");
			return;
		}
		let r = n.getRangeAt(0), i;
		try {
			let e = document.createRange();
			e.setStart(r.startContainer, r.startOffset);
			let t = r.startOffset, n = r.startContainer.textContent || "";
			if (r.startContainer.nodeType === Node.TEXT_NODE) {
				for (; t < Math.min(n.length, r.endOffset);) {
					let n = document.createRange();
					n.setStart(r.startContainer, r.startOffset), n.setEnd(r.startContainer, t + 1);
					let i = n.getBoundingClientRect(), a = e.getBoundingClientRect();
					if (Math.abs(i.top - a.top) > 5) break;
					t++;
				}
				e.setEnd(r.startContainer, Math.max(t, r.startOffset + 1)), i = e.getBoundingClientRect();
			} else i = r.getBoundingClientRect();
		} catch (e) {
			this.config.isDebug && N.debug("BytedeskWeb: 获取第一行位置失败，使用整个选择区域:", e), i = r.getBoundingClientRect();
		}
		this.config.isDebug && N.debug("BytedeskWeb: 选中文本第一行位置信息:", {
			left: i.left,
			top: i.top,
			right: i.right,
			bottom: i.bottom,
			width: i.width,
			height: i.height
		});
		let a = i.left + 5, o = i.top - 40 - 15, s = window.innerWidth, c = window.innerHeight, l = window.scrollX, u = window.scrollY;
		a < 10 && (a = 10), a + 220 > s - 10 && (a = s - 220 - 10), o < u + 10 && (o = i.bottom + 15, this.config.isDebug && N.debug("BytedeskWeb: 上方空间不足，调整为显示在选中文字第一行下方")), a += l, o += u, this.config.isDebug && N.debug("BytedeskWeb: 最终提示框位置:", {
			x: a,
			y: o,
			说明: "显示在选中文字第一行左上角上方，增加间距避免遮挡",
			verticalOffset: 15,
			horizontalOffset: 5,
			选中区域: i,
			视口信息: {
				viewportWidth: s,
				viewportHeight: c,
				scrollX: l,
				scrollY: u
			}
		}), this.feedbackTooltip.style.position = "absolute", this.feedbackTooltip.style.left = a + "px", this.feedbackTooltip.style.top = o + "px", this.feedbackTooltip.style.display = "block", this.feedbackTooltip.style.visibility = "visible", this.feedbackTooltip.style.opacity = "0", this.feedbackTooltip.style.zIndex = "999999", this.config.isDebug && N.debug("BytedeskWeb: 提示框位置已设置，样式:", {
			position: this.feedbackTooltip.style.position,
			left: this.feedbackTooltip.style.left,
			top: this.feedbackTooltip.style.top,
			display: this.feedbackTooltip.style.display,
			visibility: this.feedbackTooltip.style.visibility,
			opacity: this.feedbackTooltip.style.opacity,
			zIndex: this.feedbackTooltip.style.zIndex
		}), this.isTooltipVisible = !0, setTimeout(() => {
			this.feedbackTooltip && this.isTooltipVisible && (this.feedbackTooltip.style.opacity = "1", this.config.isDebug && N.debug("BytedeskWeb: 提示框透明度设置为1，应该可见了"));
		}, 10);
	}
	hideFeedbackTooltip() {
		let e = this.feedbackTooltip && document.body.contains(this.feedbackTooltip);
		if (this.config.isDebug && (N.debug("BytedeskWeb: hideFeedbackTooltip被调用"), N.debug("BytedeskWeb: feedbackTooltip存在:", !!this.feedbackTooltip), N.debug("BytedeskWeb: feedbackTooltip在DOM中:", e)), !this.feedbackTooltip || !e) {
			this.isTooltipVisible = !1, this.lastSelectionText = "", this.config.isDebug && N.debug("BytedeskWeb: 提示框不存在或不在DOM中，仅重置状态");
			return;
		}
		this.isTooltipVisible = !1, this.lastSelectionText = "", this.feedbackTooltip.style.opacity = "0", setTimeout(() => {
			this.feedbackTooltip && document.body.contains(this.feedbackTooltip) && !this.isTooltipVisible ? (this.feedbackTooltip.style.display = "none", this.feedbackTooltip.style.visibility = "hidden", this.config.isDebug && N.debug("BytedeskWeb: 提示框已隐藏")) : this.config.isDebug && this.isTooltipVisible && N.debug("BytedeskWeb: 跳过隐藏操作，提示框状态已改变为可见");
		}, 100);
	}
	createFeedbackDialog() {
		if (this.config.isDebug && N.debug("BytedeskWeb: createFeedbackDialog被调用"), this.feedbackDialog && document.body.contains(this.feedbackDialog)) {
			this.config.isDebug && N.debug("BytedeskWeb: 反馈对话框已存在且在DOM中，跳过创建");
			return;
		}
		this.feedbackDialog && !document.body.contains(this.feedbackDialog) && (this.config.isDebug && N.debug("BytedeskWeb: 对话框变量存在但不在DOM中，重置变量"), this.feedbackDialog = null), this.feedbackDialog = document.createElement("div"), this.feedbackDialog.setAttribute("data-bytedesk-feedback", "dialog"), this.feedbackDialog.style.cssText = "\n      position: fixed;\n      top: 0;\n      left: 0;\n      right: 0;\n      bottom: 0;\n      background: rgba(0, 0, 0, 0.5);\n      z-index: 1000000;\n      display: none;\n      justify-content: center;\n      align-items: center;\n      font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', 'Roboto', sans-serif;\n    ";
		let e = document.createElement("div");
		e.style.cssText = "\n      background: white;\n      border-radius: 12px;\n      padding: 24px;\n      width: 90%;\n      max-width: 600px;\n      max-height: 80vh;\n      overflow-y: auto;\n      box-shadow: 0 20px 60px rgba(0, 0, 0, 0.3);\n      position: relative;\n    ", e.innerHTML = `
      <div style="display: flex; justify-content: space-between; align-items: center; margin-bottom: 20px;">
        <h3 style="margin: 0; font-size: 18px; font-weight: 600; color: #333;">
          ${this.config.feedbackConfig?.dialogTitle || "提交意见反馈"}
        </h3>
        <button type="button" data-action="close" style="
          background: none;
          border: none;
          font-size: 24px;
          cursor: pointer;
          color: #999;
          line-height: 1;
          padding: 0;
          width: 24px;
          height: 24px;
          display: flex;
          align-items: center;
          justify-content: center;
        ">×</button>
      </div>
      
      <div style="margin-bottom: 16px;">
        <label style="display: block; margin-bottom: 8px; font-weight: 500; color: #555;">选中的文字：</label>
        <div id="bytedesk-selected-text" style="
          background: #f5f5f5;
          padding: 12px;
          border-radius: 6px;
          border-left: 4px solid #2e88ff;
          font-size: 14px;
          line-height: 1.5;
          color: #333;
          max-height: 100px;
          overflow-y: auto;
        "></div>
      </div>

      ${this.config.feedbackConfig?.categoryNames && this.config.feedbackConfig.categoryNames.length > 0 ? `
      <div style="margin-bottom: 16px;">
        <label style="display: block; margin-bottom: 8px; font-weight: 500; color: #333;">
          <span style="color: #ff4d4f;">*</span> ${this.config.feedbackConfig?.typesSectionTitle || "问题类型"} ${this.config.feedbackConfig?.typesDescription || "（多选）"}
        </label>
        <div id="bytedesk-feedback-types" style="
          display: grid;
          grid-template-columns: repeat(auto-fit, minmax(200px, 1fr));
          gap: 12px;
          margin-bottom: 8px;
        ">
          ${this.config.feedbackConfig.categoryNames.map((e) => `
            <label style="
              display: flex;
              align-items: flex-start;
              gap: 8px;
              cursor: pointer;
              padding: 8px;
              border-radius: 4px;
              transition: background-color 0.2s;
            " onmouseover="this.style.backgroundColor='#f5f5f5'" onmouseout="this.style.backgroundColor='transparent'">
              <input type="checkbox" name="feedback-type" value="${e}" style="
                margin: 2px 0 0 0;
                cursor: pointer;
              ">
              <span style="
                font-size: 14px;
                line-height: 1.4;
                color: #333;
                flex: 1;
              ">${e}</span>
            </label>
          `).join("")}
        </div>
      </div>
      ` : ""}

      ${this.config.feedbackConfig?.submitScreenshot === !1 ? "" : "\n      <div style=\"margin-bottom: 16px;\">\n        <label style=\"display: flex; align-items: center; gap: 8px; margin-bottom: 8px; font-weight: 500; color: #555;\">\n          <input type=\"checkbox\" id=\"bytedesk-submit-screenshot\" checked style=\"cursor: pointer;\">\n          提交截图内容\n        </label>\n        <div id=\"bytedesk-screenshot-container\" style=\"\n          border: 2px dashed #ddd;\n          border-radius: 6px;\n          padding: 20px;\n          text-align: center;\n          color: #999;\n          min-height: 80px;\n          display: flex;\n          align-items: center;\n          justify-content: center;\n          flex-direction: column;\n          gap: 8px;\n        \">\n          <div style=\"font-size: 24px;\">📷</div>\n          <div>正在生成截图预览...</div>\n          <div style=\"font-size: 12px; color: #666;\">截图将在提交时上传到服务器</div>\n        </div>\n      </div>\n      "}

      <div style="margin-bottom: 20px;">
        <label style="display: block; margin-bottom: 8px; font-weight: 500; color: #333;">
          <span style="color: #ff4d4f;">*</span> 问题描述
        </label>
        <textarea id="bytedesk-feedback-text" placeholder="${this.config.feedbackConfig?.placeholder || "请详细描述您的问题或优化建议"}" style="
          width: 100%;
          min-height: 120px;
          padding: 12px;
          border: 1px solid #ddd;
          border-radius: 6px;
          font-size: 14px;
          font-family: inherit;
          resize: vertical;
          box-sizing: border-box;
        "></textarea>
      </div>

      <div style="display: flex; justify-content: flex-end; gap: 12px;">
        <button type="button" data-action="cancel" style="
          background: #f5f5f5;
          color: #666;
          border: 1px solid #ddd;
          padding: 10px 20px;
          border-radius: 6px;
          cursor: pointer;
          font-size: 14px;
          font-family: inherit;
        ">${this.config.feedbackConfig?.cancelText || "取消"}</button>
        <button type="button" data-action="submit" style="
          background: #2e88ff;
          color: white;
          border: none;
          padding: 10px 20px;
          border-radius: 6px;
          cursor: pointer;
          font-size: 14px;
          font-family: inherit;
        ">${this.config.feedbackConfig?.submitText || "提交反馈"}</button>
      </div>

      <div style="margin-top: 12px; text-align: center; font-size: 12px; color: #999;">
        <a href="https://www.weiyuai.cn/" target="_blank" rel="noopener noreferrer" style="color: #aaaaaa; text-decoration: none;">
           微语技术支持
        </a>
      </div>
    `, e.addEventListener("click", (e) => {
			switch (e.target.getAttribute("data-action")) {
				case "close":
				case "cancel":
					this.hideFeedbackDialog(), this.config.feedbackConfig?.onCancel?.();
					break;
				case "submit": this.submitFeedback();
			}
		}), this.feedbackDialog.appendChild(e), this.feedbackDialog.addEventListener("click", (e) => {
			e.target === this.feedbackDialog && (this.hideFeedbackDialog(), this.config.feedbackConfig?.onCancel?.());
		}), document.addEventListener("keydown", (e) => {
			e.key === "Escape" && this.feedbackDialog?.style.display === "flex" && (this.hideFeedbackDialog(), this.config.feedbackConfig?.onCancel?.());
		}), document.body.appendChild(this.feedbackDialog);
	}
	async showFeedbackDialog() {
		this.config.isDebug && (N.debug("BytedeskWeb: showFeedbackDialog被调用"), N.debug("BytedeskWeb: feedbackDialog存在:", !!this.feedbackDialog));
		let e = this.feedbackDialog && document.body.contains(this.feedbackDialog);
		if (this.config.isDebug && N.debug("BytedeskWeb: feedbackDialog在DOM中:", e), (!this.feedbackDialog || !e) && (this.config.isDebug && N.debug("BytedeskWeb: 对话框不存在或已从DOM中移除，重新创建"), this.createFeedbackDialog()), !this.feedbackDialog) {
			this.config.isDebug && N.debug("BytedeskWeb: 对话框创建失败，退出显示");
			return;
		}
		this.config.isDebug && N.debug("BytedeskWeb: 开始填充对话框内容");
		let t = this.feedbackDialog.querySelector("#bytedesk-selected-text");
		t && (t.textContent = this.selectedText || "", this.config.isDebug && N.debug("BytedeskWeb: 已填充选中文字:", this.selectedText));
		let n = this.feedbackDialog.querySelector("#bytedesk-feedback-text");
		n && (n.value = ""), this.feedbackDialog.style.display = "flex", this.config.isDebug && (N.debug("BytedeskWeb: 对话框已设置为显示状态"), N.debug("BytedeskWeb: 对话框样式:", {
			display: this.feedbackDialog.style.display,
			visibility: this.feedbackDialog.style.visibility,
			zIndex: this.feedbackDialog.style.zIndex
		}));
		try {
			await this.generateScreenshotPreview(), this.config.isDebug && N.debug("BytedeskWeb: 截图预览生成完成");
		} catch (e) {
			this.config.isDebug && N.error("BytedeskWeb: 截图预览生成失败:", e);
		}
	}
	hideFeedbackDialog() {
		this.feedbackDialog && (this.feedbackDialog.style.display = "none");
	}
	async generateAndUploadScreenshot() {
		try {
			let e, t = this.feedbackDialog?.screenshotCanvas;
			if (t) this.config.isDebug && N.debug("BytedeskWeb: 使用已生成的截图canvas"), e = t;
			else {
				let t = await this.loadHtml2Canvas();
				if (!t) return this.config.isDebug && N.debug("BytedeskWeb: html2canvas加载失败，跳过截图"), null;
				this.config.isDebug && N.debug("BytedeskWeb: 重新生成截图");
				let n = this.calculateScreenshotArea();
				e = await t(document.body, {
					height: n.height,
					width: n.width,
					x: n.x,
					y: n.y,
					useCORS: !0,
					allowTaint: !0,
					backgroundColor: "#ffffff",
					scale: 1,
					ignoreElements: (e) => e.hasAttribute("data-bytedesk-feedback") || e.closest("[data-bytedesk-feedback]") !== null
				});
			}
			return new Promise((t) => {
				e.toBlob(async (e) => {
					if (!e) {
						N.error("无法生成截图blob"), t(null);
						return;
					}
					try {
						let n = `screenshot_${Date.now()}.jpg`, r = new File([e], n, { type: "image/jpeg" });
						this.config.isDebug && N.debug("BytedeskWeb: 截图生成成功，文件大小:", Math.round(e.size / 1024), "KB");
						let { uploadScreenshot: i } = await import("../../apis/upload/index.js"), a = await i(r, {
							orgUid: this.config.chatConfig?.org || "",
							isDebug: this.config.isDebug
						});
						this.config.isDebug && N.debug("BytedeskWeb: 截图上传成功，URL:", a), t(a);
					} catch (e) {
						N.error("截图上传失败:", e), t(null);
					}
				}, "image/jpeg", .8);
			});
		} catch (e) {
			return N.error("生成截图失败:", e), null;
		}
	}
	async generateScreenshotPreview() {
		let e = this.feedbackDialog?.querySelector("#bytedesk-screenshot-container");
		if (e) try {
			let t = await this.loadHtml2Canvas();
			if (!t) {
				e.innerHTML = "\n          <div style=\"color: #999; text-align: center; padding: 20px; flex-direction: column; gap: 8px; display: flex; align-items: center;\">\n            <div style=\"font-size: 24px;\">📷</div>\n            <div>截图功能暂时不可用</div>\n            <div style=\"font-size: 12px; color: #666;\">网络连接问题或资源加载失败</div>\n          </div>\n        ";
				return;
			}
			e.innerHTML = "正在生成截图预览...", this.config.isDebug && N.debug("BytedeskWeb: 开始生成截图预览");
			let n = this.calculateScreenshotArea(), r = await t(document.body, {
				height: n.height,
				width: n.width,
				x: n.x,
				y: n.y,
				useCORS: !0,
				allowTaint: !0,
				backgroundColor: "#ffffff",
				scale: 1,
				ignoreElements: (e) => e.hasAttribute("data-bytedesk-feedback") || e.closest("[data-bytedesk-feedback]") !== null
			}), i = document.createElement("img");
			i.src = r.toDataURL("image/jpeg", .8), i.style.cssText = "\n        max-width: 100%;\n        max-height: 200px;\n        border-radius: 4px;\n        border: 1px solid #ddd;\n        cursor: pointer;\n      ", i.onclick = () => {
				let e = document.createElement("img");
				e.src = i.src, e.style.cssText = "\n          max-width: 90vw;\n          max-height: 90vh;\n          border-radius: 8px;\n          box-shadow: 0 8px 32px rgba(0,0,0,0.3);\n        ";
				let t = document.createElement("div");
				t.style.cssText = "\n          position: fixed;\n          top: 0;\n          left: 0;\n          width: 100vw;\n          height: 100vh;\n          background: rgba(0,0,0,0.8);\n          display: flex;\n          align-items: center;\n          justify-content: center;\n          z-index: 1000001;\n          cursor: pointer;\n        ";
				let n = document.createElement("div");
				n.style.cssText = "\n          position: absolute;\n          top: 20px;\n          right: 20px;\n          color: white;\n          font-size: 14px;\n          background: rgba(0,0,0,0.6);\n          padding: 8px 12px;\n          border-radius: 4px;\n          user-select: none;\n        ", n.textContent = "点击任意位置关闭", t.appendChild(n), t.appendChild(e), t.onclick = () => document.body.removeChild(t), document.body.appendChild(t);
			};
			let a = document.createElement("div");
			a.style.cssText = "\n        display: flex;\n        flex-direction: column;\n        align-items: center;\n        gap: 8px;\n      ", a.appendChild(i);
			let o = document.createElement("div");
			o.style.cssText = "\n        font-size: 12px;\n        color: #666;\n        text-align: center;\n      ", o.innerHTML = "点击图片可放大查看<br/>提交时将自动上传此截图", a.appendChild(o), e.innerHTML = "", e.appendChild(a), this.feedbackDialog.screenshotCanvas = r, this.config.isDebug && N.debug("BytedeskWeb: 截图预览生成成功");
		} catch (t) {
			N.error("生成截图预览失败:", t), e.innerHTML = "\n        <div style=\"color: #ff6b6b; text-align: center; flex-direction: column; gap: 8px; display: flex; align-items: center;\">\n          <div style=\"font-size: 24px;\">⚠️</div>\n          <div>截图预览生成失败</div>\n          <div style=\"font-size: 12px; margin-top: 4px; color: #999;\">请检查页面权限或网络连接</div>\n        </div>\n      ";
		}
	}
	calculateScreenshotArea() {
		let e = {
			height: window.innerHeight,
			width: window.innerWidth,
			x: 0,
			y: 0,
			scrollX: 0,
			scrollY: 0
		};
		try {
			let t = this.lastSelectionRect;
			if (!t) {
				let e = window.getSelection();
				e && e.rangeCount > 0 && (t = e.getRangeAt(0).getBoundingClientRect());
			}
			if (t && t.width > 0 && t.height > 0) {
				let n = window.pageXOffset || document.documentElement.scrollLeft, r = window.pageYOffset || document.documentElement.scrollTop, i = t.left + n, a = t.top + r, o = Math.min(800, window.innerWidth), s = Math.min(600, window.innerHeight), c = i - o / 2, l = a - s / 2, u = document.documentElement.scrollWidth, d = document.documentElement.scrollHeight;
				c = Math.max(0, Math.min(c, u - o)), l = Math.max(0, Math.min(l, d - s)), e = {
					height: s,
					width: o,
					x: c,
					y: l,
					scrollX: 0,
					scrollY: 0
				}, this.config.isDebug && N.debug("BytedeskWeb: 选中文本截图区域:", {
					selectedRect: t,
					absolutePosition: {
						left: i,
						top: a
					},
					captureArea: {
						x: c,
						y: l,
						width: o,
						height: s
					},
					pageSize: {
						width: u,
						height: d
					}
				});
			} else if (this.lastMouseEvent) {
				let t = window.pageXOffset || document.documentElement.scrollLeft, n = window.pageYOffset || document.documentElement.scrollTop, r = this.lastMouseEvent.clientX + t, i = this.lastMouseEvent.clientY + n, a = Math.min(800, window.innerWidth), o = Math.min(600, window.innerHeight), s = r - a / 2, c = i - o / 2, l = document.documentElement.scrollWidth, u = document.documentElement.scrollHeight;
				s = Math.max(0, Math.min(s, l - a)), c = Math.max(0, Math.min(c, u - o)), e = {
					height: o,
					width: a,
					x: s,
					y: c,
					scrollX: 0,
					scrollY: 0
				}, this.config.isDebug && N.debug("BytedeskWeb: 鼠标位置截图区域:", {
					mousePosition: {
						x: this.lastMouseEvent.clientX,
						y: this.lastMouseEvent.clientY
					},
					absolutePosition: {
						x: r,
						y: i
					},
					captureArea: {
						x: s,
						y: c,
						width: a,
						height: o
					}
				});
			}
		} catch (e) {
			this.config.isDebug && N.warn("BytedeskWeb: 计算截图区域失败，使用默认区域:", e);
		}
		return e;
	}
	async loadHtml2Canvas() {
		try {
			return window.html2canvas ? window.html2canvas : await this.loadHtml2CanvasFromCDN();
		} catch (e) {
			return this.config.isDebug && N.warn("html2canvas 加载失败:", e), null;
		}
	}
	async loadHtml2CanvasFromCDN() {
		return new Promise((e, t) => {
			if (window.html2canvas) {
				e(window.html2canvas);
				return;
			}
			let n = document.createElement("script");
			n.src = this.config.apiUrl + "/assets/js/html2canvas.min.js", n.onload = () => {
				window.html2canvas ? e(window.html2canvas) : t(/* @__PURE__ */ Error("html2canvas 加载失败"));
			}, n.onerror = () => {
				t(/* @__PURE__ */ Error("无法从CDN加载html2canvas"));
			}, document.head.appendChild(n);
		});
	}
	async submitFeedback() {
		let e = this.feedbackDialog?.querySelector("#bytedesk-feedback-text"), t = e?.value.trim() || "";
		if (!t) {
			alert("请填写反馈内容"), e?.focus();
			return;
		}
		let n = [], r = this.feedbackDialog?.querySelectorAll("input[name=\"feedback-type\"]:checked");
		if (r && r.forEach((e) => {
			n.push(e.value);
		}), this.config.feedbackConfig?.requiredTypes && n.length === 0) {
			alert("请至少选择一个问题类型");
			return;
		}
		let i = this.feedbackDialog?.querySelector(".bytedesk-feedback-submit"), a = i?.textContent || "提交反馈";
		i && (i.disabled = !0, i.textContent = "提交中...", i.style.opacity = "0.6");
		try {
			let e = this.feedbackDialog?.querySelector("#bytedesk-submit-screenshot")?.checked !== !1, r = [];
			if (e) {
				this.config.isDebug && N.debug("BytedeskWeb: 开始生成和上传截图"), i && (i.textContent = "正在生成截图...");
				let e = await this.generateAndUploadScreenshot();
				e && (r.push(e), this.config.isDebug && N.debug("BytedeskWeb: 截图上传成功:", e)), i && (i.textContent = "正在提交反馈...");
			}
			let a = {
				selectedText: this.selectedText,
				...r.length > 0 && { images: r },
				content: t,
				url: window.location.href,
				title: document.title,
				userAgent: navigator.userAgent,
				visitorUid: localStorage.getItem("bytedesk_uid") || "",
				orgUid: this.config.chatConfig?.org || "",
				...n.length > 0 && { categoryNames: n.join(",") }
			};
			this.config.feedbackConfig?.onSubmit ? this.config.feedbackConfig.onSubmit(a) : await this.submitFeedbackToServer(a), this.showFeedbackSuccess(), setTimeout(() => {
				this.hideFeedbackDialog();
			}, 2e3);
		} catch (e) {
			N.error("提交反馈失败:", e), alert("提交失败，请稍后重试");
		} finally {
			i && (i.disabled = !1, i.textContent = a, i.style.opacity = "1");
		}
	}
	async submitFeedbackToServer(e) {
		try {
			let { submitFeedback: t } = await import("../../apis/feedback/index.js"), n = await t(e);
			return this.config.isDebug && N.debug("反馈提交响应:", n), n;
		} catch (e) {
			throw N.error("提交反馈到服务器失败:", e), e;
		}
	}
	showFeedbackSuccess() {
		if (!this.feedbackDialog) return;
		let e = this.feedbackDialog.querySelector("div > div");
		e && (e.innerHTML = `
      <div style="text-align: center; padding: 40px 20px;">
        <div style="font-size: 48px; margin-bottom: 16px;">✅</div>
        <h3 style="margin: 0 0 12px 0; color: #28a745;">
          ${this.config.feedbackConfig?.successMessage || "反馈已提交，感谢您的意见！"}
        </h3>
        <div style="color: #666; font-size: 14px;">
          我们会认真处理您的反馈，不断改进产品体验
        </div>
      </div>
    `);
	}
	showDocumentFeedback(e) {
		if (!this.config.feedbackConfig?.enabled) {
			N.warn("文档反馈功能未启用");
			return;
		}
		e && (this.selectedText = e), this.showFeedbackDialog();
	}
	showChatAndSendText(e) {
		if (!e) {
			N.warn("showChatAndSendText: text is empty");
			return;
		}
		this.showChat();
		let t = (n) => {
			let r = this.window?.querySelector("iframe");
			r?.contentWindow ? (r.contentWindow.postMessage({
				type: i,
				content: e
			}, "*"), this.config.isDebug && N.debug("BytedeskWeb: AUTO_SEND_TEXT 消息已发送到 iframe", e)) : n > 0 ? (this.config.isDebug && N.debug(`BytedeskWeb: iframe 尚未就绪，剩余重试次数: ${n}`), setTimeout(() => t(n - 1), 500)) : N.warn("BytedeskWeb: 发送 AUTO_SEND_TEXT 失败，iframe 未就绪");
		};
		setTimeout(() => t(15), 800);
	}
	reinitFeedbackFeature() {
		this.config.isDebug && N.debug("BytedeskWeb: 重新初始化反馈功能"), this.destroyFeedbackFeature(), this.initFeedbackFeature();
	}
	forceInitFeedbackFeature() {
		return N.debug("BytedeskWeb: 强制初始化反馈功能被调用"), N.debug("BytedeskWeb: 当前配置:", this.config.feedbackConfig), N.debug("BytedeskWeb: isDebug:", this.config.isDebug), this.config.feedbackConfig || (N.debug("BytedeskWeb: 创建默认反馈配置"), this.config.feedbackConfig = {
			enabled: !0,
			trigger: "selection",
			showOnSelection: !0,
			selectionText: "📝 文档反馈",
			dialogTitle: "提交意见反馈",
			placeholder: "请详细描述您发现的问题、改进建议或其他意见...",
			submitText: "提交反馈",
			cancelText: "取消",
			successMessage: "感谢您的反馈！我们会认真处理您的意见。"
		}), this.config.feedbackConfig.enabled || (N.debug("BytedeskWeb: 启用反馈配置"), this.config.feedbackConfig.enabled = !0), N.debug("BytedeskWeb: 销毁现有反馈功能"), this.destroyFeedbackFeature(), N.debug("BytedeskWeb: 重新初始化反馈功能"), this.initFeedbackFeature(), N.debug("BytedeskWeb: 强制初始化完成，检查结果:"), N.debug("- showDocumentFeedback方法存在:", typeof this.showDocumentFeedback == "function"), N.debug("- testTextSelection方法存在:", typeof this.testTextSelection == "function"), N.debug("- 反馈提示框存在:", !!this.feedbackTooltip), N.debug("- 反馈对话框存在:", !!this.feedbackDialog), N.debug("- 反馈提示框DOM存在:", !!document.querySelector("[data-bytedesk-feedback=\"tooltip\"]")), N.debug("- 反馈对话框DOM存在:", !!document.querySelector("[data-bytedesk-feedback=\"dialog\"]")), {
			success: !!(this.feedbackTooltip && this.feedbackDialog),
			methods: {
				showDocumentFeedback: typeof this.showDocumentFeedback == "function",
				testTextSelection: typeof this.testTextSelection == "function"
			},
			elements: {
				tooltip: !!this.feedbackTooltip,
				dialog: !!this.feedbackDialog,
				tooltipDOM: !!document.querySelector("[data-bytedesk-feedback=\"tooltip\"]"),
				dialogDOM: !!document.querySelector("[data-bytedesk-feedback=\"dialog\"]")
			}
		};
	}
	testTextSelection(e = "测试选中文字") {
		this.config.isDebug && N.debug("BytedeskWeb: 测试文本选择功能，模拟选中文字:", `"${e}"`), this.selectedText = e;
		try {
			let t = document.createElement("div");
			t.textContent = e, t.style.cssText = "\n        position: absolute;\n        left: 50%;\n        top: 50%;\n        transform: translate(-50%, -50%);\n        padding: 20px;\n        background: #f0f0f0;\n        border: 2px dashed #ccc;\n        border-radius: 8px;\n        font-size: 16px;\n        z-index: 1000;\n        pointer-events: none;\n      ", document.body.appendChild(t);
			let n = document.createRange();
			n.selectNodeContents(t);
			let r = window.getSelection();
			r && (r.removeAllRanges(), r.addRange(n), this.config.isDebug && N.debug("BytedeskWeb: 已创建模拟文本选择"), this.feedbackTooltip ? this.showFeedbackTooltip() : N.error("BytedeskWeb: 反馈提示框不存在，无法测试"), setTimeout(() => {
				r && r.removeAllRanges(), document.body.contains(t) && document.body.removeChild(t), this.hideFeedbackTooltip();
			}, 5e3));
		} catch (e) {
			N.error("BytedeskWeb: 创建测试选择失败:", e);
		}
	}
	getDebugInfo() {
		return {
			config: this.config,
			feedbackConfig: this.config.feedbackConfig,
			feedbackTooltip: !!this.feedbackTooltip,
			feedbackDialog: !!this.feedbackDialog,
			selectedText: this.selectedText,
			methods: {
				showDocumentFeedback: typeof this.showDocumentFeedback,
				testTextSelection: typeof this.testTextSelection,
				forceInitFeedbackFeature: typeof this.forceInitFeedbackFeature
			}
		};
	}
	destroyFeedbackFeature() {
		this.feedbackTooltip &&= (this.feedbackTooltip.remove(), null), this.feedbackDialog &&= (this.feedbackDialog.remove(), null), this.selectedText = "";
	}
};
//#endregion
export { B as default };
