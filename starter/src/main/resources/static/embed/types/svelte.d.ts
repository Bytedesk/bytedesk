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

declare interface BytedeskConfig {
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

export declare const BytedeskSvelte: (node: HTMLElement, config: BytedeskConfig & {
    locale?: string;
}) => {
    update(nextConfig: BytedeskConfig & {
        locale?: string;
    }): void;
    destroy(): void;
};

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

declare interface FeedbackConfig {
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

declare interface FeedbackData {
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
