declare interface Animation_2 {
    enabled?: boolean;
    duration?: number;
    type?: 'ease' | 'linear' | 'ease-in' | 'ease-out' | 'ease-in-out';
}

declare interface BrowseConfig {
    referer?: string;
    referrer?: string;
    url?: string;
    title?: string;
    [key: string]: string | number | undefined;
}

declare interface BubbleConfig {
    show?: boolean;
    icon?: string;
    title?: string;
    subtitle?: string;
    messages?: BubbleMessageItem[];
    autoRotate?: boolean;
    rotateInterval?: number;
    switchMode?: BubbleSwitchMode;
}

declare interface BubbleMessageItem {
    icon?: string;
    title?: string;
    subtitle?: string;
}

declare type BubbleSwitchMode = 'fade' | 'slide-up' | 'ticker';

declare interface ButtonConfig {
    show?: boolean;
    icon?: string;
    text?: string;
    width?: number;
    height?: number;
    action?: 'chat' | 'thread' | 'webrtc' | 'call' | 'ticket';
    previewImageUrl?: string;
    previewImageAlt?: string;
    onClick?: () => void;
}

export declare interface BytedeskConfig {
    isDebug?: boolean;
    forceRefresh?: boolean;
    mode?: 'floating' | 'inline';
    container?: string | HTMLElement;
    inlineConfig?: {
        autoShow?: boolean;
        showBubble?: boolean;
        mode?: 'container' | 'fixed-right';
        width?: number;
        zIndex?: number;
        offsetTop?: number;
        offsetBottom?: number;
    };
    apiUrl?: string;
    htmlUrl?: string;
    embedUrl?: string;
    chatPath?: string;
    threadPath?: string;
    webrtcPath?: string;
    callPath?: string;
    realtimePath?: string;
    ticketPath?: string;
    placement?: 'bottom-left' | 'bottom-right';
    marginBottom?: number;
    marginSide?: number;
    autoPopup?: boolean;
    autoPopupDelay?: number;
    draggable?: boolean;
    locale?: string;
    /**
     * 是否在 ChatHeader 显示“切换显示模式”按钮（弹窗 <-> 嵌入页面右侧）。
     * 默认 false（不显示）。设为 true 可显示该按钮。
     * 仅在嵌入宿主（window.parent !== window）时生效。
     */
    showToggleViewModeButton?: boolean;
    /**
     * 是否在 ChatHeader 左侧显示“历史会话”按钮（打开左侧抽屉，可查看历史会话消息或新建会话）。
     * 默认 false（不显示）。
     * 支持运行时通过 setConfig({ showHistoryButton }) 原地同步到已打开的聊天窗口，不会重载 iframe。
     */
    showHistoryButton?: boolean;
    /**
     * 是否在 ChatHeader 显示“居中放大”按钮：点击后在当前宿主页面内将聊天窗口居中放大
     *（不新开浏览器 tab、不重载聊天页面），再次点击恢复到原来的位置和大小。
     * 仅在嵌入宿主（window.parent !== window）的弹窗（floating）模式下生效。
     * 默认 true（显示）。支持运行时通过 setConfig({ showCenterMaximizeButton }) 原地同步，不重载 iframe。
     */
    showCenterMaximizeButton?: boolean;
    /**
     * 是否在 ChatHeader 显示“最大化”按钮：点击后在新的浏览器 tab 中打开聊天页面。
     * 默认 false（隐藏）。支持运行时通过 setConfig 原地同步。
     */
    showMaximizeButton?: boolean;
    /**
     * 是否在 ChatHeader 显示“最小化”按钮。默认 true（显示）。
     * 支持运行时通过 setConfig 原地同步。
     */
    showMinimizeButton?: boolean;
    /**
     * 是否在 ChatHeader 显示“关闭”按钮。默认 true（显示）。
     * 支持运行时通过 setConfig 原地同步。
     */
    showCloseButton?: boolean;
    inviteConfig?: InviteConfig;
    tabsConfig?: TabsConfig;
    bubbleConfig?: BubbleConfig;
    buttonConfig?: ButtonConfig;
    buttonsConfig?: ButtonConfig[];
    feedbackConfig?: FeedbackConfig;
    chatConfig?: ChatConfig;
    browseConfig?: BrowseConfig;
    animation?: Animation_2;
    window?: WindowConfig;
    minimizedBarConfig?: MinimizedBarConfig;
    theme?: Theme;
    onInit?: () => void;
    onShowChat?: () => void;
    onHideChat?: () => void;
    onMessage?: (message: string, type: string) => void;
    onMessageBubbleClick?: (event: MessageBubbleClickEvent) => void;
    onConfigChange?: (config: BytedeskConfig) => void;
    onVisitorInfo?: (uid: string, visitorUid: string) => void;
    /**
     * 切换显示模式回调（弹窗 <-> 嵌入页面右侧）。
     * 当 iframe 内 ChatHeader 点击切换按钮时触发。
     *
     * 默认（handleViewModeSwitchInternally 未设为 false）时，SDK 先原地切换显示模式
     *（复用同一个 iframe，不销毁实例、不重载聊天页面），切换完成后再调用本回调通知宿主，
     * 宿主通常只需同步自身的 UI 状态（例如通过 onConfigChange 回写的 config.mode）。
     *
     * 若宿主需要自行接管切换（例如自己做 destroy / remount），请同时：
     *   1. 设置 handleViewModeSwitchInternally: false
     *   2. 提供本回调
     * 此时 SDK 不会自行切换，只把 nextMode 交给回调。
     * nextMode: 'floating' | 'inline'
     */
    onToggleViewMode?: (nextMode: 'floating' | 'inline') => void;
    /**
     * 是否由 SDK 内部处理显示模式切换（弹窗 <-> 嵌入页面右侧），默认 true。
     * - true（默认）：SDK 原地切换（复用同一个 iframe，不重载聊天页面），然后调用 onToggleViewMode 通知宿主。
     * - false：SDK 不自行切换，只调用 onToggleViewMode，由宿主接管（兼容旧的 destroy / remount 用法）。
     * 未提供 onToggleViewMode 时，无论此值如何，均由 SDK 自行切换。
     */
    handleViewModeSwitchInternally?: boolean;
    /**
     * “居中放大”状态变化回调。点击 ChatHeader 的“居中放大”按钮、点击遮罩空白处、
     * 或宿主直接调用 toggleCenterMaximize() 导致状态变化时触发。
     * maximized: true = 已在当前页面内居中放大；false = 已恢复到原位置和大小
     */
    onCenterMaximizeChange?: (maximized: boolean) => void;
}

declare class BytedeskWeb {
    private config;
    private originalBodyPaddingRight;
    private resizeHandler;
    private resizeDebounceTimer;
    private resizeObserver;
    private messageHandler;
    private windowTransitionHandler;
    private unreadBadgeMode;
    private unreadBadgeCount;
    private bubble;
    private bubbleContainer;
    private minimizedBar;
    private buttonElements;
    private buttonPreviewElement;
    private buttonPreviewHideTimer;
    private window;
    private centerMaximizeOverlay;
    private centerMaximizeRestoreStyle;
    private centerMaximizeAnimation;
    private embedNavBar;
    private isEmbedMode;
    private embedCurrentUrl;
    private inviteDialog;
    private contextMenu;
    private hideTimeout;
    private isVisible;
    private isDragging;
    private isMinimizedBarDragging;
    private dragDidMove;
    private windowState;
    private loopCount;
    private loopTimer;
    private isDestroyed;
    private allowedEmbedPolicyKey;
    private embedPolicyRevision;
    private pendingEmbedPolicyKey;
    private embedInitStarted;
    private embedInitFinished;
    private isWindowDragging;
    private windowDragState;
    private initVisitorPromise;
    private getUnreadMessageCountPromise;
    private clearUnreadMessagesPromise;
    private feedbackTooltip;
    private feedbackDialog;
    private selectedText;
    private selectionDebounceTimer;
    private isTooltipVisible;
    private lastSelectionText;
    private lastMouseEvent;
    private lastSelectionRect;
    private bubbleMessages;
    private bubbleMessageIndex;
    private bubbleMessageTimer;
    private bubbleMessageTransitionTimer;
    private bubbleMessageViewportElement;
    private bubbleMessageContentElement;
    private bubblePendingMessageElement;
    private bubbleTickerTrackElement;
    private bubbleTickerStyleElement;
    private bubbleIconElement;
    private bubbleTitleElement;
    private bubbleSubtitleElement;
    constructor(config: BytedeskConfig);
    private setupApiUrl;
    private authorizeEmbed;
    private mergeConfig;
    private isInlineMode;
    private isInlineFixedRightMode;
    private getInlineFixedRightWidth;
    private getInlineFixedRightTopOffset;
    private getInlineFixedRightBottomOffset;
    private applyInlineFixedRightBodySpacing;
    private restoreInlineFixedRightBodySpacing;
    private isFloatingMode;
    private resolveContainer;
    private getWindowParent;
    private isElementAttached;
    private detachElement;
    /**
     * 因配置变化/重建而移除当前聊天窗口。
     * 若窗口正处于“居中放大”，先恢复状态并移除遮罩：旧窗口上的内联定位记录随窗口一起失效，
     * 否则遮罩会残留在页面上，且新窗口会被误判为仍在放大态。
     */
    private detachChatWindowForRebuild;
    private clearResizeSubscriptions;
    private refreshFloatingUi;
    private getMinimizedBarLabel;
    private createMinimizedBarIcon;
    private createMinimizedBarLabelElement;
    private hideDefaultFloatingUi;
    private restoreDefaultFloatingUi;
    private removeMinimizedBar;
    private showMinimizedBar;
    private restoreMinimizedWindow;
    private isCenterMaximized;
    /**
     * “居中放大”时的目标尺寸：默认撑满视口并四周留白，可由 window.centerMaxWidth / centerMaxHeight 限制。
     */
    private getCenterMaximizedSize;
    private applyCenterMaximizedLayout;
    private getCenterMaximizeZIndex;
    private animateCenterMaximizeTransition;
    private cancelCenterMaximizeAnimation;
    private createCenterMaximizeOverlay;
    private showCenterMaximizeOverlay;
    private removeCenterMaximizeOverlay;
    /**
     * 在当前宿主页面内切换“居中放大”：
     * - 放大：复用同一个聊天窗口与 iframe（不新开浏览器 tab、不重载页面），居中放大并铺一层半透明遮罩
     * - 恢复：还原到放大前的位置与尺寸（含用户拖动后的位置）
     * 仅弹窗（floating）模式生效；内联停靠面板本身占据页面右侧，不适用。
     */
    toggleCenterMaximize(): void;
    private bringWindowToFrontOfCenterOverlay;
    private restoreWindowFromCenterMaximized;
    /**
     * 窗口被销毁/重建前调用：若仍处于居中放大，先还原窗口状态与遮罩，避免遮罩残留。
     */
    private exitCenterMaximizeForTeardown;
    private updateChatWindowLayout;
    private refreshChatIframeUrl;
    /**
     * 比较聊天 iframe 的两个地址是否"等价"，等价则不应重新赋值 iframe.src
     *（即使值完全相同，赋值也会触发页面重载；宿主重渲染时常会传入内容相同但引用不同的
     * chatConfig/theme 等对象）。
     *
     * 比较时会剔除仅影响展示、不影响页面内容的参数：
     * - viewMode / draggable：只决定 ChatHeader 的切换按钮图标与拖动开关，原地切换显示模式时
     *   已通过 postMessage(VIEW_MODE_CHANGED)（同源时还会 replaceState）同步到 iframe 内部，
     *   因此这两项变化不需要重载页面；否则切换显示模式会被宿主随后的 setConfig 重新刷新。
     * - tab 等其它参数保留比较（切换页签确实需要导航）。
     *
     * iframe.src 返回浏览器规范化后的绝对地址，而 generateChatUrl 可能返回相对路径，
     * 需统一为绝对地址再比较。
     */
    private isSameChatUrl;
    setTheme(themeConfig: Partial<NonNullable<BytedeskConfig["theme"]>>): void;
    setConfig(nextConfig: Partial<BytedeskConfig>, options?: SetConfigOptions): void;
    private getPrimaryActionFromConfig;
    private syncChatPathByAction;
    private getDefaultConfig;
    private getDefaultTabsConfig;
    private getEffectiveButtonConfigs;
    private hasVisibleButtons;
    private isMultiButtonLayout;
    private applyConfiguredButtonVisibility;
    private hideBubbleMessageElement;
    private triggerButtonAction;
    private hideButtonPreview;
    private cancelButtonPreviewHide;
    private scheduleHideButtonPreview;
    private showButtonPreview;
    private createButtonElement;
    init(): Promise<void>;
    _initVisitor(): Promise<any>;
    private _browseVisitor;
    private getBrowserInfo;
    private getOSInfo;
    private getDeviceInfo;
    _getUnreadMessageCount(): Promise<any>;
    getUnreadMessageCount(): Promise<any>;
    initVisitor(): Promise<any>;
    browseVisitor(): Promise<void>;
    clearBrowseFailedLimit(): void;
    clearVisitorInfo(): void;
    forceInitVisitor(): Promise<any>;
    private removeUnreadBadgeElement;
    private renderUnreadBadge;
    setUnreadMessageCount(count: number): number;
    showUnreadDot(): void;
    clearUnreadBadge(): void;
    clearUnreadMessages(): Promise<any>;
    private getBubbleMessages;
    private getBubbleSwitchMode;
    private buildBubbleMessageContentNode;
    private buildBubbleTickerItemNode;
    private destroyBubbleTicker;
    private setBubbleTickerRunning;
    private initBubbleTicker;
    private renderBubbleMessage;
    private syncBubbleViewportHeight;
    private cleanupPendingBubbleMessage;
    private stopBubbleMessageTransition;
    private transitionBubbleMessage;
    private stopBubbleMessageRotation;
    private startBubbleMessageRotation;
    private createBubble;
    private createChatWindow;
    private createEmbedNavBar;
    private createEmbedNavButton;
    private updateEmbedUrlDisplay;
    private showEmbedNavBar;
    /**
     * 确保嵌入导航栏存在并适配窗口布局。
     * - 新窗口：createChatWindow 已创建，直接复用
     * - 旧窗口（无导航栏）：动态注入导航栏并调整布局
     */
    private ensureEmbedNavBar;
    private hideEmbedNavBar;
    private getEnabledEmbeddedTabs;
    private getDefaultEmbeddedTab;
    /**
     * ChatHeader 窗口控制按钮的最终可见性。
     * - 新标签页最大化默认隐藏，其余按钮默认显示，支持运行时通过 setConfig 原地同步
     * - 内联（嵌入页面右侧/宿主容器）为停靠面板：仅隐藏不适用的“居中放大”按钮；
     *   最小化/关闭保持旧行为，“最大化（新标签页打开）”可从停靠面板跳出到独立页面
     */
    private getWindowControlVisibility;
    private hasWindowControlUpdate;
    /**
     * 向 iframe 发送一条消息，targetOrigin 由 iframe 实际地址派生（同 syncHistoryButtonToIframe）。
     * iframe 未就绪/地址不可解析时退回 "*"，由 visitor 侧校验 event.source。
     */
    private postMessageToIframe;
    /**
     * 原地同步 ChatHeader 窗口控制按钮显隐（不重载 iframe，保留草稿与消息）。
     */
    private syncWindowControlsToIframe;
    /**
     * 原地同步“居中放大”状态到 iframe（不重载）：visitor 据此切换按钮图标（放大 <-> 恢复）。
     */
    private syncIframeCenterMaximizeState;
    private generateChatUrl;
    private normalizePath;
    private getChatPageBaseUrl;
    private getChatPathByTab;
    private setupMessageListener;
    private clearMessageListener;
    private handleLocalStorageData;
    /**
     * 向 iframe 发送消息
     */
    sendMessageToIframe(message: any): void;
    /**
     * 原地同步“历史会话”按钮显隐（不重载 iframe）。
     * - 使用 iframe 实际地址派生的 targetOrigin，避免将消息广播到任意 origin；
     *   iframe 尚未加载（about:blank）或地址不可解析时退回 "*"，由 visitor 侧校验 event.source。
     * - iframe 未就绪时本次消息丢失可接受：iframe 随后创建/重建时 URL 参数已携带最新初始值。
     */
    private syncHistoryButtonToIframe;
    resetAnonymousVisitor(): void;
    showChat(config?: Partial<BytedeskConfig>): void;
    hideChat(options?: {
        preserveFloatingUiHidden?: boolean;
    }): void;
    showThread(config?: Partial<BytedeskConfig>): void;
    showWebrtc(config?: Partial<BytedeskConfig>): void;
    showCall(config?: Partial<BytedeskConfig>): void;
    /**
     * 在 SDK 弹窗窗口中打开实时语音对话页面（默认 /webrtc/tts-realtime）。
     * 与 showCall 同样仅切换 chatPath，复用同一个弹窗与 iframe；
     * 强制刷新以保证从其他页面（含 showEmbed 嵌入页）切换时可靠加载实时语音页。
     */
    showRealtime(config?: Partial<BytedeskConfig>): void;
    showTicket(config?: Partial<BytedeskConfig>): void;
    /**
     * 嵌入式显示外部网页（如帮助文档、产品页面等）
     * @param url - 要嵌入显示的外部网页完整 URL
     * @param title - 导航栏自定义标题，未传时兜底显示网址
     */
    showEmbed(url: string, title?: string): void;
    /**
     * 处理 iframe 内 ChatHeader 的切换显示模式请求。
     * 默认由 SDK 原地切换（复用同一个 iframe，不重载聊天页面），再调用 onToggleViewMode 通知宿主；
     * 宿主设置 handleViewModeSwitchInternally=false 且提供回调时，交由宿主接管。
     */
    private handleToggleViewModeRequest;
    /**
     * 切换显示模式：floating（弹窗） <-> inline（嵌入页面右侧）
     * 由 iframe 内 ChatHeader 按钮通过 postMessage 触发，也可由宿主直接调用。
     * 默认原地切换：复用现有聊天窗口（含 iframe），只重排布局与浮动 UI，不销毁实例、不重载 iframe。
     */
    toggleViewMode(): void;
    /**
     * 切换到弹窗（floating）模式
     */
    switchToFloatingMode(): void;
    /**
     * 切换到内联嵌入（inline）模式
     */
    switchToInlineMode(): void;
    /**
     * 应用指定显示模式（floating/inline），供宿主直接调用。
     * 与 toggleViewMode 不同，此方法接收显式 nextMode，而非自动取反当前模式。
     */
    applyViewMode(nextMode: "floating" | "inline"): void;
    /**
     * 显示模式切换的统一入口：满足条件时原地切换，否则降级为销毁重建（旧行为）。
     */
    private setViewMode;
    /**
     * 能否原地切换：窗口已挂载，且当前/目标都不是宿主容器内嵌模式
     *（容器内嵌需要把 iframe 跨容器移动，仍然走重建）。
     * currentInlineConfig 传切换前的 inlineConfig（setConfig 路径下 this.config 已是新值）。
     */
    private canSwitchViewModeInPlace;
    /**
     * 原地切换显示模式：复用现有聊天窗口（含 iframe），只重排布局与浮动 UI。
     * 不销毁实例、不重建 iframe，因此不会重新加载 visitor 聊天页面，也不会丢失对话上下文。
     */
    private switchViewMode;
    /**
     * 切到内联时清理所有浮动 UI（气泡、邀请框、最小化条、悬浮预览）。
     * 与 rebuildForViewMode 的清理集合保持一致。
     */
    private teardownFloatingUi;
    /**
     * 同步 iframe 内部的模式感知，不重载页面：
     * a) 同源时用 history.replaceState 原地更新 iframe 的地址栏参数（不触发导航）
     * b) postMessage 通知 iframe 模式变化（跨域也可用），visitor 据此更新 ChatHeader 图标/拖动开关
     */
    private syncIframeViewMode;
    /**
     * FLIP 位移动画：先记录旧位置，布局切换后从旧位置平滑过渡到新位置。
     * 遵守 animation.enabled=false、animation.duration 与 prefers-reduced-motion。
     */
    private animateWindowTransition;
    private clearWindowTransitionHandler;
    private restoreWindowTransition;
    /**
     * 降级路径：销毁现有 UI 并按新模式重建（会重载 iframe）。
     * 仅在无法原地切换时使用：窗口未挂载，或涉及宿主容器内嵌（inlineConfig.mode === "container"）。
     */
    private rebuildForViewMode;
    private minimizeWindow;
    /**
     * “最大化”（ChatHeader 右上角按钮）：在新浏览器 tab 中打开聊天页面。
     * 默认隐藏，可通过 showMaximizeButton: true 显示；在不离开当前页面的前提下放大请使用
     * “居中放大”按钮（showCenterMaximizeButton，默认显示）。
     */
    private toggleMaximize;
    /** 当前是否处于“居中放大”状态（宿主可读取，用于同步自身 UI） */
    isCenterMaximizedState(): boolean;
    private handleWindowDragStart;
    private handleWindowDragMove;
    private handleWindowDragEnd;
    private setupResizeListener;
    destroy(): void;
    private createInviteDialog;
    showInviteDialog(): void;
    hideInviteDialog(): void;
    handleInviteLoop(): void;
    showButton(): void;
    hideButton(): void;
    showBubble(): void;
    hideBubble(): void;
    private createContextMenu;
    private showContextMenu;
    private hideContextMenu;
    private togglePlacement;
    /**
     * 初始化文档反馈功能
     */
    private initFeedbackFeature;
    /**
     * 设置文本选择监听器
     */
    private setupTextSelectionListener;
    /**
     * 带防抖的文本选择处理
     */
    private handleTextSelectionWithDebounce;
    /**
     * 处理文本选择
     */
    private handleTextSelection;
    /**
     * 创建反馈提示框（含"问AI"和"文档反馈"两个按钮）
     */
    private createFeedbackTooltip;
    /**
     * 显示反馈提示框
     */
    private showFeedbackTooltip;
    /**
     * 隐藏反馈提示框
     */
    private hideFeedbackTooltip;
    /**
     * 创建反馈对话框
     */
    private createFeedbackDialog;
    /**
     * 显示反馈对话框
     */
    private showFeedbackDialog;
    /**
     * 隐藏反馈对话框
     */
    private hideFeedbackDialog;
    /**
     * 生成页面截图并上传到服务器
     * @returns 返回上传后的截图URL，如果失败则返回null
     */
    private generateAndUploadScreenshot;
    /**
     * 生成截图预览（不上传到服务器）
     */
    private generateScreenshotPreview;
    /**
     * 计算选中文本附近的截图区域
     */
    private calculateScreenshotArea;
    /**
     * 动态加载 html2canvas
     */
    private loadHtml2Canvas;
    /**
     * 从CDN加载html2canvas
     */
    private loadHtml2CanvasFromCDN;
    /**
     * 提交反馈
     */
    private submitFeedback;
    /**
     * 提交反馈到服务器
     */
    private submitFeedbackToServer;
    /**
     * 显示反馈成功消息
     */
    private showFeedbackSuccess;
    /**
     * 公共方法：显示反馈对话框
     */
    showDocumentFeedback(selectedText?: string): void;
    /**
     * 公共方法：显示聊天窗口并自动发送选中的文本
     * @param text - 要自动发送的文本内容
     */
    showChatAndSendText(text: string): void;
    /**
     * 公共方法：重新初始化反馈功能
     */
    reinitFeedbackFeature(): void;
    /**
     * 公共方法：强制初始化反馈功能（用于调试）
     */
    forceInitFeedbackFeature(): {
        success: boolean;
        methods: {
            showDocumentFeedback: boolean;
            testTextSelection: boolean;
        };
        elements: {
            tooltip: boolean;
            dialog: boolean;
            tooltipDOM: boolean;
            dialogDOM: boolean;
        };
    };
    /**
     * 公共方法：测试文本选择功能
     */
    testTextSelection(text?: string): void;
    /**
     * 公共方法：获取调试信息
     */
    getDebugInfo(): {
        config: BytedeskConfig;
        feedbackConfig: FeedbackConfig | undefined;
        feedbackTooltip: boolean;
        feedbackDialog: boolean;
        selectedText: string;
        methods: {
            showDocumentFeedback: "string" | "number" | "bigint" | "boolean" | "symbol" | "undefined" | "object" | "function";
            testTextSelection: "string" | "number" | "bigint" | "boolean" | "symbol" | "undefined" | "object" | "function";
            forceInitFeedbackFeature: "string" | "number" | "bigint" | "boolean" | "symbol" | "undefined" | "object" | "function";
        };
    };
    /**
     * 公共方法：销毁反馈功能
     */
    private destroyFeedbackFeature;
}
export default BytedeskWeb;

declare interface ChatConfig {
    org: string;
    t: string;
    sid: string;
    title?: string;
    uid?: string;
    visitorUid?: string;
    nickname?: string;
    avatar?: string;
    mobile?: string;
    email?: string;
    note?: string;
    channel?: string;
    goodsInfo?: string;
    orderInfo?: string;
    extra?: string;
    vipLevel?: string;
    debug?: boolean;
    draft?: boolean;
    settingsUid?: string;
    loadHistory?: boolean;
    threadDetail?: string | boolean;
    visitorProfile?: string | boolean;
    tags?: string | string[];
    [key: string]: string | number | boolean | string[] | undefined;
}

export declare interface FeedbackConfig {
    enabled?: boolean;
    trigger?: 'selection' | 'button' | 'both';
    showOnSelection?: boolean;
    selectionText?: string;
    askAiText?: string;
    buttonText?: string;
    dialogTitle?: string;
    placeholder?: string;
    submitText?: string;
    cancelText?: string;
    successMessage?: string;
    categoryNames?: string[];
    requiredTypes?: boolean;
    typesSectionTitle?: string;
    typesDescription?: string;
    submitScreenshot?: boolean;
    onSubmit?: (feedback: FeedbackData) => void;
    onCancel?: () => void;
    onAskAi?: (selectedText: string) => void;
}

export declare interface FeedbackData {
    selectedText: string;
    images?: string[];
    content: string;
    categoryNames?: string;
    url: string;
    title: string;
    userAgent: string;
    visitorUid?: string;
    orgUid?: string;
}

declare interface InviteConfig {
    show?: boolean;
    text?: string;
    icon?: string;
    delay?: number;
    loop?: boolean;
    loopDelay?: number;
    loopCount?: number;
    acceptText?: string;
    rejectText?: string;
    onAccept?: () => void;
    onReject?: () => void;
    onClose?: () => void;
    onOpen?: () => void;
}

declare interface MessageBubbleClickEvent {
    uid?: string;
    type?: string;
    content?: unknown;
    navigateToPath?: string | null;
    extra?: unknown;
    position?: string;
    status?: string;
}

declare interface MinimizedBarConfig {
    text?: string;
}

declare interface SetConfigOptions {
    replaceChatConfig?: boolean;
    replaceTabsConfig?: boolean;
}

declare interface TabsConfig {
    messages?: boolean;
    thread?: boolean;
    help?: boolean;
}

declare interface Theme {
    mode?: 'light' | 'dark' | 'system';
    textColor?: string;
    backgroundColor?: string;
}

declare interface WindowConfig {
    width?: number;
    height?: number;
    centerMaxWidth?: number;
    centerMaxHeight?: number;
    zIndex?: number;
}

export { }
