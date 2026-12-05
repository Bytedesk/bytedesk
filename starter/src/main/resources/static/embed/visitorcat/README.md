# VisitorCat Web Embed — 把小黑猫嵌入任意网页

> 一行 `<script>`，把 **VisitorCat 3D / 2D 打字小黑猫** 嵌入你自己的网站、博客、文档站或 Web 应用。
> 猫会响应**整页的键盘与鼠标**，可以摸头呼噜、点鼻子打喷嚏、切换 7 款皮肤，并且**桌面端功能完全不受影响**。

[English](./embed.en.md) · [仓库主页](https://github.com/bytedesk/visitorCat) · [问题反馈](https://github.com/bytedesk/visitorCat/issues)

---

## 🚀 快速开始（CDN，无需构建）

```html
<!-- 1. 放一个容器，尺寸由你决定 -->
<div id="visitorcat" style="width:100%;height:360px"></div>

<!-- 2. 引入单文件脚本（已内联 CSS 与 3D 引擎，无任何外部依赖） -->
<script src="https://github.com/bytedesk/visitorCat/raw/main/frontend/apps/visitorCat/examples/vanilla-demo/visitorcat-embed.js"></script>

<!-- 3. 挂载 -->
<script>
  const cat = new VisitorCat({ target: '#visitorcat' });
  cat.on.ready(() => console.log('VisitorCat ready, engine =', cat.currentMode));
</script>
```

就这么简单。脚本会自动把样式注入一次，并在容器内创建 2D / 3D 两块画布。

---

## 📦 通过 npm 使用

```bash
npm install visitorcat-embed
```

包内只有一个文件，适合用 `<script>`、 bundler 或 `<link>` 任一方式引入：

```ts
// 作为全局脚本（推荐，与 CDN 完全一致）
// <script src="node_modules/visitorcat-embed/visitorcat-embed.js"></script>
declare const VisitorCat: typeof import('visitorcat-embed').VisitorCatEmbed;
const cat = new VisitorCat({ target: '#visitorcat' });
```

> 包的 `main` / `browser` 字段都指向 `visitorcat-embed.js`。它是 **IIFE** 格式，加载后挂载 `window.VisitorCat`，因此适合直接用 `<script>` 标签引入；用 bundler 时也请通过 `<script>` 或 `import 'visitorcat-embed'` 的**副作用导入**方式加载，而不是 `import { VisitorCat } from …`。

---

## ⚙️ 配置项 `new VisitorCat(options)`

| 选项 | 类型 | 默认 | 说明 |
| --- | --- | --- | --- |
| `target` | `string \| HTMLElement` | `#visitorcat` | 容器（CSS 选择器或元素）。不存在时自动在 `body` 末尾创建。 |
| `mode` | `'3d' \| '2d'` | `'3d'` | 渲染引擎。`'3d'` 会按需加载 WebGL，**不可用时自动回退 2D** 并触发 `on.fallback`。 |
| `skin` | `string` | `'black'` | 内置皮肤 id，见 [`VisitorCat.skins`](#-皮肤)。 |
| `skinConfig` | `CatSkinConfig` | — | 自定义皮肤（与桌面端 MCP「AI 捏猫」同一套 schema），优先级高于 `skin`。 |
| `layout` | `'65' \| '108'` | `'65'` | 键盘配列。 |
| `orientation` | `'cat' \| 'viewer'` | `'cat'` | 键盘朝向：面向猫咪 / 面向观众。 |
| `listenGlobalInput` | `boolean` | `true` | 监听 `window` 上的键鼠事件，让猫响应**整个页面**。设为 `false` 则只响应容器内的指针，键盘需用 `keyEvent()` 手动转发。 |
| `keyBubbles` | `boolean` | `true` | 按键气泡。 |
| `sound` | `boolean` | `true` | 呼噜声 / 打字音效（受浏览器自动播放策略约束，首次用户交互后才会出声）。 |
| `tailMode` | `'smart' \| 'custom' \| 'edge' \| 'off'` | `'smart'` | 尾巴拍键模式。 |
| `tailKeys` | `string[]` | `['enter','space','bs','esc']` | `tailMode: 'custom'` 时尾巴负责的键 id。 |
| `collar` | `'none' \| 'red' \| 'blue' \| 'pink' \| 'green'` | `'none'` | **3D 专用**：项圈铃铛颜色。 |
| `headphones` | `boolean` | `false` | **3D 专用**：电竞耳机。 |
| `scale` | `number` | `1` | 渲染缩放，范围 `0.2 – 1.5`。 |
| `fpsCap` | `0 \| 30 \| 60` | `0` | 帧率上限，`0` = 自适应（闲置时自动降频省电）。 |
| `privacyMode` | `boolean` | `false` | 隐私模式：闭眼、不显示任何按键。 |
| `className` | `string` | — | 追加到容器上的额外 class，方便宿主自定义样式。 |
| `draggable` | `boolean` | `false` | **拎起拖动**：按住猫咪拖动可把它移到浏览器窗口任意位置。短按仍然是摸头 / 点鼻子，只有移动（或按住 220ms）才会变成拖动。详见 [拖动](#-拖动到任意位置)。 |
| `persistPosition` | `boolean` | `false` | 把拖动后的位置存入 `localStorage`，刷新后猫回到上次位置。需开启 `draggable`。 |
| `storageKey` | `string` | `visitorcat_embed_position` | `persistPosition` 使用的存储键；同一页面挂多个实例时请各自指定。 |
| `dragBounds` | `'viewport' \| 'none'` | `'viewport'` | 是否把拖动限制在浏览器视口内（至少保留 48px 可抓取）。 |
| `transparent` | `boolean` | `false` | **只显示角色**：把宿主容器的 `background / border / box-shadow / border-radius / outline` 置为透明，画布本身就是透明的，于是屏幕上只剩猫。`destroy()` 时原样恢复。默认 `false`（保留宿主自己的盒子样式）。 |
| `contextMenu` | `boolean \| { lang?: 'zh' \| 'en', hide?: string[] }` | `true` | **内置右键菜单**：在猫上右键即弹出皮肤 / 外观 / 行为 / 引擎 / 表情动作 / 销毁实例的设置菜单，宿主零代码。传 `false` 关闭（仍屏蔽原生菜单）；传对象可强制语言或隐藏分组（`hide: ['emotes', 'instance']` 等）。详见[右键菜单](#-右键菜单)。 |
| `edgePeek` | `boolean` | `true` | **贴边躲藏（Edge-Peek）**：拖动时把猫推过浏览器左 / 右边缘（或把光标顶到边上），猫就会收起桌子、从边缘探出头；松手后**齐边吸附**到该侧（保留纵向位置）。鼠标悬停时探头，再拖离边缘即取消。四角 120 px 与上下边永不触发。需要 `draggable`。详见[贴边躲藏](#-贴边躲藏edge-peek)。 |
| `chat` | `VisitorCatChatConfigOptions` | — | **客服对话**（移植自 `visitorSdk`）：在猫旁边显示一个气泡入口，弹出一个嵌入 Bytedesk 对话页面的面板，顶栏可切换语言 / 颜色主题；**点击猫**即可打开。传 `{ enabled: true, chatConfig: { org, t, sid } }` 开启。详见[客服对话](#-客服对话)。 |

> **键盘安全边界**：当事件目标是 `<input>` / `<textarea>` / `<select>` / `contentEditable`，或按下了 `Ctrl` / `⌘` / `Alt` 组合键时，SDK **不会**消费按键——用户的输入框永远不会被猫干扰。

---

## 🎨 皮肤

```js
VisitorCat.skins; // ['black', 'ragdoll', 'dafeiyu', 'orange-tabby', 'calico', 'tuxedo', 'siamese']
```

| id | 名称 | 说明 |
| --- | --- | --- |
| `black` | 小黑猫 | 经典默认 |
| `ragdoll` | 布偶猫 | |
| `orange-tabby` | 大橘猫 | |
| `calico` | 三花猫 | |
| `tuxedo` | 奶牛猫 | |
| `siamese` | 暹罗猫 | |
| `dafeiyu` | 🐳 大肥鱼（鲸鱼娘） | **仅 2D**。选中时自动切到 2D 引擎。 |

也可以传 `skinConfig` 使用自定义皮肤（与 MCP「AI 捏猫」输出一致）。

---

## 🧰 实例 API

### 只读属性

| 属性 | 说明 |
| --- | --- |
| `currentMode` | 当前实际渲染引擎：`'3d'` 或 `'2d'`（WebGL 回退后为 `'2d'`）。 |
| `currentSkin` | 当前皮肤 id。 |
| `element` | 容器 DOM 元素。 |
| `VisitorCat.version` | 构建版本号。 |
| `VisitorCat.skins` | 可用皮肤 id 列表。 |
| `menuOpen` | 内置右键菜单当前是否打开。 |
| `currentPeekEdge` | 当前贴边停靠的边缘：`'left'` / `'right'`，自由悬浮时为 `'none'`。 |
| `chatEnabled` | 是否已启用客服对话（`chat.enabled`）。 |
| `chatOpen` | 对话面板当前是否打开。 |
| `chatLocale` | 对话当前**解析后**的语言（不会是 `'auto'`），未启用对话时为 `null`。 |
| `chatThemeMode` | 对话当前**解析后**的颜色主题（`'light'` / `'dark'`，不会是 `'system'`），未启用时为 `null`。 |
| `chatVisitorUid` | 对话在 Bytedesk 注册得到的访客 uid（注册前为 `''`）。 |
| `VisitorCat.CHAT_LOCALES` | 对话支持的语言列表（宿主自绘语言选择器时可用）。 |

### 事件 `cat.on.<event>(fn)` → 返回取消订阅函数

| 事件 | 回调参数 | 触发时机 |
| --- | --- | --- |
| `ready` | — | 挂载完成并请求首帧后（3D 为异步加载，此事件在引擎就绪时触发）。 |
| `tap` | `zone: 'nose' \| 'chin' \| 'tail' \| 'head' \| 'body'` | 用户点击猫咪身体区域。 |
| `fallback` | `reason: string` | WebGL 不可用，已回退到 2D。 |
| `sleep` | — | 猫进入深度睡眠（可用于埋点或暂停外部动画）。 |
| `dragstart` | `pos: { x, y }` | 猫被拎起、开始拖动。 |
| `drag` | `pos: { x, y }` | 拖动过程中每一次移动（视口坐标，CSS 像素）。 |
| `dragend` | `pos: { x, y, edge? }` | 猫被放下（或调用 `setPosition()` / `resetPosition()`）；贴边停靠时带 `edge`。 |
| `peek` | `edge: 'left' \| 'right' \| 'none'` | 贴边状态变化：停靠到某侧边缘时为 `'left'` / `'right'`，被拖离或释放时为 `'none'`。 |
| `menu` | `open: boolean` | 内置右键菜单打开 / 关闭（`openMenu()`、右键、选中一项、`Esc`、点击菜单外都会触发）。 |
| `chatopen` | — | 对话面板打开完成（点击猫、气泡入口、`openChat()`、对话页自身的「最大化」）。 |
| `chatclose` | — | 对话面板关闭完成（关闭按钮、`closeChat()`、对话页自身的「关闭 / 最小化」）。 |
| `chatlocale` | `locale: string` | 对话语言变化（`'auto'` 已解析成具体语言）。 |
| `chattheme` | `mode: 'light' \| 'dark'` | 对话颜色主题变化（`'system'` 已解析成实际模式，操作系统切换时也会触发）。 |

```js
const off = cat.on.tap((zone) => console.log('tapped', zone));
off(); // 取消订阅
```

### 外观与渲染

```js
cat.setMode('3d' | '2d');
cat.setSkin('ragdoll');                       // 或传 CatSkinConfig
cat.setLayout('108', 'viewer');
cat.setTail('custom', ['enter', 'space']);
cat.setCollar('red');                         // 3D
cat.setHeadphones(true);                      // 3D
cat.setKeyBubbles(false);
cat.setScale(1.2);
cat.setFpsCap(30);
cat.setPrivacyMode(true);
cat.setOrbit(true);                           // 3D：拖动旋转视角（关闭后恢复摸头）
```

### 声音

```js
cat.setSound(false); // 关闭呼噜 / 打字音效
```

### 程序化输入（`listenGlobalInput: false` 时尤其有用）

```js
cat.keyDown(0x41);   // Windows VK 码，与桌面端后端一致
cat.keyUp(0x41);
cat.keyEvent(domKeyboardEvent);          // 直接转发一个 KeyboardEvent
cat.mouseDown('left' | 'right' | 'middle');
cat.mouseUp('left');
cat.mouseWheel();
cat.pointerMove(0.5, 0.3);               // 容器内归一化坐标，驱动眼神与屏幕鼠标
cat.privacyTyping();                     // 隐私模式下的「正在输密码」信号
```

### 互动动作（与桌面端 / 官网试玩一致）

```js
cat.curious();        cat.grumpy();      cat.sleep();       cat.wake();
cat.happy();          cat.tailPat();     cat.boop();        cat.chinScratch();
cat.tailPoke();       cat.scruff();      cat.doze();        cat.yawn();
cat.stretch();        cat.groom();       cat.knead();
```

### 生命周期

```js
cat.resize();   // 手动重新测量容器（通常由 ResizeObserver 自动完成）
cat.stop();     // 暂停渲染，保留实例
cat.start();    // 恢复渲染
cat.destroy();  // 移除监听器、停止循环、释放 WebGL、清理容器
```

`destroy()` 可安全重复调用；销毁后可用 `new VisitorCat(...)` 在同一容器重新挂载。`destroy()` 会把容器恢复到挂载前的内联样式（包括拖动产生的 `position: fixed`），但**不会**清除已保存的位置——重新挂载后猫仍会回到用户放下它的地方。要彻底归位请先调用 `resetPosition()`。若启用了客服对话，`destroy()` 也会一并移除气泡入口与对话面板。

### 右键菜单

```js
cat.openMenu();             // 在猫的中心打开内置菜单
cat.openMenu(120, 80);      // 或在指定视口坐标打开
cat.closeMenu();
cat.menuOpen;               // true / false
cat.setContextMenu(false);  // 运行时关闭（右键不再弹菜单，原生菜单也仍被屏蔽）
cat.setContextMenu(true);   // 重新开启
cat.setContextMenu({ lang: 'en', hide: ['emotes', 'instance'] }); // 改配置：重建菜单
cat.on.menu((open) => console.log('menu', open ? 'opened' : 'closed'));
```

### 客服对话

```js
cat.openChat();                       // 打开对话面板（首次调用才创建 iframe）
cat.closeChat();                      // 关闭面板（iframe 保留，会话状态不丢）
cat.toggleChat();
cat.chatOpen;                         // true / false
cat.chatLocale;                       // 解析后的语言，例如 'zh-cn'
cat.chatThemeMode;                    // 解析后的主题，'light' | 'dark'
cat.chatVisitorUid;                   // Bytedesk 访客 uid

cat.setChatLocale('en');              // 切换对话语言（面板文案 + 对话页 lang 参数）
cat.setChatLocale('auto');            // 跟随 <html lang> → navigator.language
cat.setChatTheme({ mode: 'dark' });   // 只改主题模式，保留主题色
cat.setChatTheme({ backgroundColor: '#f97316', textColor: '#fff' }); // 只改主题色
cat.setChatConfig({ org: 'df_org_uid', t: '2', sid: 'df_rt_uid' });  // 替换会话参数
cat.setChatBubbleVisible(false);      // 隐藏气泡入口（点击猫 / openChat 仍可用）
cat.restartChat();                    // 清除访客身份并重新加载，开始新会话
cat.disableChat();                    // 关闭对话功能并移除其 DOM
cat.on.chatopen(() => console.log('chat opened'));
```

> 上述方法在未启用 `chat` 时均为**安全空操作**，不会抛错。

---

## 💬 客服对话

把 **Bytedesk 在线客服**挂到猫身上——架构与官方 `bytedesk-web` SDK 一致：

```
气泡入口 ──点击──▶ 弹窗面板 = 顶栏（语言 · 主题 · 重新开始 · 关闭）
                           + <iframe src="https://<htmlUrl>/chat?org=…&lang=…&mode=…">
```

对话本身由 Bytedesk 访客端页面（`apps/visitor`）提供，会话（`org` / `t` / `sid` / 访客信息）、语言（`lang`）和颜色主题（`mode` / `backgroundColor` / `textColor`）全部通过 URL 参数传入——所以「切换语言 / 主题」就是改参数 + 重载 iframe，不在 SDK 里重复实现任何聊天协议。面板与气泡以 `position: fixed` 挂在 `<body>`、`z-index 2147483001/3002`，样式全部以 `.visitorcat-chat` 前缀隔离。

```js
const cat = new VisitorCat({
  target: '#visitorcat',
  draggable: true,
  chat: {
    enabled: true,
    // 对话页所在站点与后端 API，默认 https://cdn.weiyuai.cn / https://api.weiyuai.cn
    htmlUrl: 'https://cdn.weiyuai.cn',
    apiUrl: 'https://api.weiyuai.cn',
    chatConfig: { org: 'df_org_uid', t: '2', sid: 'df_rt_uid' },  // 必填 org
    locale: 'auto',                       // 'auto' | 'zh-cn' | 'zh-tw' | 'en' | 'ja-jp' | 'ko-kr' | …
    theme: { mode: 'system', backgroundColor: '#0066ff', textColor: '#ffffff' },
    bubble: { show: true, icon: '👋', title: '需要帮助吗？' },
    window: { width: 380, height: 640 },
    showRestart: true,                    // 顶栏「重新开始对话」
    launcher: 'button',                   // 'button' | 'bubble' | 'none'（猫即入口时用 'none'）
    header: 'bar',                        // 'bar' | 'none'（不加外层顶栏时用 'none'）
    openOnTap: true,                      // 点击猫即弹出对话
    tapZones: ['nose', 'head'],           // 可选：仅这些身体区域的点击才打开
  },
});
cat.on.chatopen(() => console.log('对话已打开'));
```

| `chat` 选项 | 类型 | 默认 | 说明 |
| --- | --- | --- | --- |
| `enabled` | `boolean` | `false` | 开启客服对话。 |
| `htmlUrl` | `string` | `https://cdn.weiyuai.cn` | 对话页（`/chat` 等）所在站点。 |
| `apiUrl` | `string` | `https://api.weiyuai.cn` | Bytedesk REST API，用于注册访客（`/visitor/api/v1/init`）。 |
| `chatPath` | `string` | `/chat` | 文字对话页面路径。 |
| `chatConfig` | `object` | — | 会话参数：`org`（**必填**）、`t`（`'1'` 工作组 / `'2'` 机器人）、`sid`、`visitorUid` / `nickname` / `avatar` / `mobile` / `email` / `note`、`loadHistory`、路由 `tags`，以及其他对话页支持的参数。 |
| `locale` | `string` | `'auto'` | 面板文案 + 对话页语言。`'auto'` 按 `<html lang>` → `navigator.language` 解析。 |
| `messages` | `object` | — | 按语言覆盖面板 / 气泡文案（`title`、`openChat`、`close`、`bubbleSubtitle`、`light` / `dark` / `system` …）。 |
| `theme` | `{ mode, backgroundColor, textColor }` | `{ mode: 'system' }` | 颜色主题。`mode: 'system'` 跟随操作系统并在切换时实时更新；`backgroundColor` 同时作用于顶栏 / 气泡入口按钮与对话页主色。 |
| `bubble` | `{ show, icon, title }` | `{ show: true, icon: '👋' }` | 气泡入口。 |
| `window` | `{ width, height }` | `380 × 640` | 面板尺寸（桌面端，自动限制在视口内；移动端全屏）。 |
| `showRestart` | `boolean` | `true` | 顶栏显示「重新开始对话」。 |
| `launcher` | `'button' \| 'bubble' \| 'none'` | `'button'` | 猫旁边的入口：`'button'` 圆形按钮 + 文字气泡；`'bubble'` 仅气泡；`'none'` 不显示任何入口——**由猫本身（配合 `openOnTap`）作为客服入口**，适合「猫就是客服形象」的场景。三种模式下 `openChat()` 都可用。 |
| `header` | `'bar' \| 'none'` | `'bar'` | 弹窗外观：`'bar'` 在 iframe 上方加一条顶栏（语言 / 主题 / 重新开始 / 关闭）；`'none'` 不加任何外层顶栏——弹窗里只有对话页本身，对话页自带顶栏的「关闭 / 最小化」通过 `postMessage` 同样能关闭弹窗，`Esc` 也可关闭。 |
| `openOnTap` | `boolean` | `true` | **点击猫**打开对话（快速点击，不含拖动 / 右键）。 |
| `tapZones` | `CatHitZone[]` | 全部 | 仅这些身体区域的点击才打开对话。 |
| `onOpen` / `onClose` | `() => void` | — | 面板打开 / 关闭回调。 |

**行为细节：**

- **入口位置**：气泡默认贴在猫的右上角；当猫位于视口右侧约 35% 区域（或贴边停靠在右边）时自动翻到左侧，避免与在右侧打开的面板重叠。拖动猫、贴边停靠、`setPosition()` 时入口都会**实时跟随**。
- **面板位置**：桌面端在猫所在的一侧打开（距视口边缘 16 px），纵向对齐猫的位置并保证完整可见；移动端（≤ 768 px）全屏。
- **对话页自身按钮**：对话页顶栏的「关闭 / 最小化」通过 `postMessage` 通知宿主关闭面板（与 `visitorSdk` 同一协议），因此两条路径都能关。`header: 'none'` 时这是面板唯一的关闭按钮（外加 `Esc`）。只信任来自本面板 iframe 的消息，其他窗口伪造的 `postMessage` 会被忽略。
- **语言持久化**：`setChatLocale()` 显式设置的语言会存入 `localStorage`（`visitorcat_chat_locale`），下次挂载时沿用；主题模式同理（`visitorcat_chat_theme_mode`）。访客 uid 与官方 SDK 共用 `BYTEDESK_UID` / `BYTEDESK_VISITOR_UID`，同一浏览器下身份互通。
- **访客注册**：首次打开面板时调用 `/visitor/api/v1/init` 注册访客（昵称 / 头像 / 备注 / 手机 / 邮箱），失败不影响对话——对话页会自行注册。

---

## 🖱️ 右键菜单

SDK 内置了一个与桌面端同款的**右键设置菜单**——宿主页面**无需写任何代码**，在猫上单击右键即可打开（原生菜单被屏蔽）。菜单以 `position: fixed` 挂在 `<body>` 上、`z-index: 2147483100`，因此永远不会被容器裁切，也永远盖在被拖动（`position: fixed`）的猫之上。

```js
const cat = new VisitorCat({ target: '#visitorcat' });          // 右键菜单默认开启
const cat = new VisitorCat({ target: '#visitorcat', contextMenu: false }); // 关闭
const cat = new VisitorCat({ target: '#visitorcat', contextMenu: { lang: 'en', hide: ['emotes', 'instance'] } });
```

| 分组 | 内容 |
| --- | --- |
| 皮肤 | 7 款内置皮肤，✓ 标记当前（大肥鱼会自动切到 2D）。 |
| 外观 | 透明模式开关、项圈颜色（无 / 红 / 蓝 / 粉 / 绿）、耳机开关。 |
| 行为 | 任意拖动、360° 旋转视角、音效、隐私模式、位置归位（未开启拖动时置灰）。 |
| 引擎 | 渲染模式（3D / 2D）、键盘布局（65% / 108）。 |
| 表情与动作 | 好奇 / 生气 / 睡觉 / 叫醒 / 开心 / 戳鼻子 / 挠下巴 / 戳尾巴 / 踩奶。 |
| 销毁实例 | 调用 `destroy()`；宿主可监听 `on.menu` 或自行重新 `new VisitorCat(...)`。 |

交互细节：

- **语言**自动跟随页面：`<html lang>` 以 `zh` 开头用中文，其它用英文（也可用 `contextMenu.lang` 强制指定）。
- 桌面端**悬停即展开**子菜单（三级），触屏 / 键盘为点击展开；子菜单空间不足时自动翻到父级左侧，保证父级行始终可悬停。
- 分组右侧显示实时状态摘要（如 `3D · 65%`、`transparent · 蓝`），每一项的 ✓ 与实例真实状态同步。
- `Esc` 逐级返回 / 关闭；点击菜单外任意处、页面滚动、窗口缩放均关闭；支持 `↑ ↓ ← → Enter` 全键盘操作。
- 所有样式类均以 `visitorcat-ctx` 前缀作用域隔离，不会与宿主页面冲突。

---

## 🖱️ 拖动到任意位置

开启 `draggable` 后，用户可以像桌面端一样**拎起小猫的后颈**把它拖到浏览器窗口的任何位置——猫会被提起、四肢悬垂摆动，松手时落回并压扁一下（复用桌面端同一套物理）。

```js
const cat = new VisitorCat({
  target: '#visitorcat',
  draggable: true,          // 可拖动
  persistPosition: true,    // 刷新后记住位置
});
cat.on.dragstart((p) => console.log('picked up at', p));
cat.on.dragend((p) => console.log('dropped at', p));
```

### 点击 vs 拖动

为不破坏"摸头 / 点鼻子"的交互，按下后按下表判定（与桌面端一致）：

| 操作 | 结果 |
| --- | --- |
| 按下后 **未移动**、**< 220 ms** 松开 | 点击：摸头 / 戳鼻子 / 戳尾巴（触发 `tap`），**不拖动** |
| 按下后移动 **≥ 4 px** | 立即开始拖动（触发 `dragstart`） |
| 按下后原地 **按住 ≥ 220 ms** | 开始拖动（无需先移动，适合触屏"按住再拖"） |

### 实现方式与宿主注意事项

- 拖动开始时 SDK 会把容器**提升为 `position: fixed`**（记录当前屏幕坐标与尺寸，因此不会跳动），并用内联样式 `left / top` 跟随指针；`z-index` 设为 `2147483000` 以盖在页面之上。无论容器原本是静态布局、flex 子项还是 grid 单元格都适用。
- `resetPosition()` 会**完整恢复**容器挂载前的内联样式，猫回到原布局位置；`destroy()` 同样会恢复。
- 默认 `dragBounds: 'viewport'`：拖出屏幕时至少保留 **48 px** 在视口内，保证猫始终抓得回来。设为 `'none'` 则允许完全拖出。
- **跟随窗口缩放**：浏览器窗口（或移动端可视视口）大小变化时，SDK 自动把 `position: fixed` 的猫重新收进视口，**永远不会被遮到看不见**。停靠在右 / 下边缘的猫保持到该边缘的间距（像客服挂件一样跟着窗口角走），停在左 / 上的猫保持原位；Edge-Peek 贴边的猫继续齐边、仅纵向重新夹取到完全可见。窗口比猫还小时贴齐左上角，保证能抓回来。拖动过程中不会被此逻辑打断。
- 开启 `draggable` 后容器会有 `touch-action: none`，**触屏拖动不会触发页面滚动**。
- 容器上会按状态切换 class：`visitorcat-draggable`（可拖）、`visitorcat-dragging`（正在拖，含阴影与 `grabbing` 光标）。
- 与 `setOrbit(true)` 同时开启时，**在猫身上按下优先旋转视角**，不会移动容器。

> ⚠️ **悬浮宠物会遮挡页面内容。** 这是"随意拖到任意位置"的固有特性：猫可能盖住宿主的按钮或链接。建议宿主在猫可能覆盖的关键区域周围留白，或提供"隐藏 / 归位"入口（调用 `resetPosition()` 或 `stop()`）。

### 位置 API

```js
cat.getPosition();               // { x, y, edge? } 视口坐标；贴边时带 edge
cat.setPosition({ x: 80, y: 120 });  // 等同于把它拖到那里（会按 dragBounds 夹取）
cat.setPosition({ x: 0, y: 300, edge: 'left' });  // 直接停靠到左边缘（Edge-Peek）
cat.resetPosition();             // 回到原布局位置、取消贴边，并清除已保存的位置
cat.setDraggable(false);         // 运行时关闭拖动（进行中的拖动会立即结束，贴边也会释放）
cat.currentPeekEdge;             // 'none' | 'left' | 'right'
cat.setEdgePeek(false);          // 关闭贴边（已停靠的猫会被释放）
cat.on.peek((edge) => console.log('peek', edge));
```

---

## 🧲 贴边躲藏（Edge-Peek）

与桌面端同款的"推到屏幕边缘就躲进去"手势，在网页里对**浏览器视口的左 / 右边缘**生效。开启 `draggable` 即默认开启（`edgePeek: false` 可关）。

```js
const cat = new VisitorCat({ target: '#visitorcat', draggable: true, persistPosition: true });
```

### 触发与判定（移植自桌面端 `detect_corner_safe_peek_edge`）

拖动过程中，SDK 实时判定意图，并在光标于某侧边缘**停留 ≥ 200 ms** 后给出**预览**：猫先收起桌子、从边缘探出头；此时松手即**正式停靠**——容器齐边吸附（`left: 0` 或 `right: 0`），纵向位置保留。判定规则：

| 条件 | 结果 |
| --- | --- |
| 猫被推出左 / 右边缘 **≥ 24%** 自身宽度 | 进入该侧贴边 |
| 光标顶到边缘 **≤ 8 px** 且猫被推出 **≥ 8%** | 进入该侧贴边 |
| 光标位于**四角 120 px 范围内**，或在上 / 下边缘附近 | **永不触发**（角落里停放的猫不会被"吸走"） |
| 从贴边状态把猫拖离边缘再松手 | 取消贴边；**同一次拖动内**回到原边缘不会重新吸附 |

### 停靠之后

- **悬停探头**：鼠标移到停靠的猫头上，它会多探出来一点（引擎 `peekHover`），移开即缩回。
- **拖离取消**：抓住它拖离边缘即可拉出；沿边缘上下拖也不会重新吸附（见上表）。
- **记住状态**：`persistPosition` 会连同 `edge` 一起保存，刷新后猫回到同一边缘并保持贴边。窗口变窄时仍齐边吸附到对应侧。
- **自动释放**：`resetPosition()`、`setDraggable(false)`、`setEdgePeek(false)` 都会释放停靠。
- 容器带 `visitorcat-peek-left` / `visitorcat-peek-right` class 与 `data-visitorcat-peek` 属性，`cursor: grab`，方便宿主做样式钩子。

> 💡 停靠时容器整体仍在视口内（齐边而不是半隐藏），因此不会出现"看不见的矩形命中区"问题；透明模式下画面里只有探出头的猫。

---

## 👻 只显示角色（透明模式）

默认情况下 SDK **不画任何背景**——2D 引擎用 `clearRect`，3D 用透明 WebGL 画布——你在页面上看到的"矩形"来自**宿主容器自己的样式**（背景、边框、阴影），拖动时自然也会跟着走。开启 `transparent: true` 后，SDK 会主动把容器的这些可见盒子属性置为透明：

```js
const cat = new VisitorCat({ target: '#visitorcat', draggable: true, transparent: true });
cat.setTransparent(false);       // 运行时恢复宿主原有样式
```

被置透明的属性：`background-color / background-image`、四边 `border-*-color`（**不改 `border-width`**，因此布局尺寸不变）、`box-shadow`、`outline-color / outline-style`、`border-radius`。原始的内联值会被记住，`destroy()` / `setTransparent(false)` 时逐项还原（原本由样式表提供的值会重新生效）。

> 拖动时 SDK **不会**给容器画矩形阴影或圆角——猫不是矩形，"拎起"的后颈动画 + `grabbing` 光标已足够表达。

> ⚠️ **透明 + 可拖动的命中率陷阱。** 透明只是"看不见"，容器的**矩形命中区域依然存在**：被拖到按钮上方的猫会**无声地拦截点击**，而用户完全看不出原因。请务必：
> - 把容器尺寸设得尽量贴合猫（例如 320×300），而不是撑满整块区域；
> - 拖动后让猫停留在非关键 UI 的位置，或提供"归位 / 隐藏"入口（`resetPosition()` / `stop()`）；
> - 必要时在宿主侧给容器加 `pointer-events` 策略（例如闲置几秒后把容器设为 `pointer-events: none`，鼠标移近时恢复）。

---

## 🧩 与框架配合

### React

```tsx
import { useEffect, useRef } from 'react';

export function VisitorCatWidget() {
  const hostRef = useRef<HTMLDivElement>(null);
  const catRef = useRef<InstanceType<typeof window.VisitorCat> | null>(null);
  useEffect(() => {
    const cat = new window.VisitorCat({
      target: hostRef.current!,
      mode: '3d',
      chat: { enabled: true, chatConfig: { org: 'df_org_uid', t: '2', sid: 'df_rt_uid' } },
    });
    catRef.current = cat;
    return () => cat.destroy();     // 卸载时必须销毁，避免 WebGL 上下文泄漏（对话 DOM 也会一并移除）
  }, []);
  // 语言 / 主题走命令式 API：不重建实例、不打断拖动位置
  return (
    <>
      <div ref={hostRef} style={{ width: '100%', height: 360 }} />
      <button onClick={() => catRef.current?.setChatLocale('en')}>English</button>
      <button onClick={() => catRef.current?.setChatTheme({ mode: 'dark' })}>🌙</button>
    </>
  );
}
```

> 完整的 React 集成（含 `<VisitorCat />` 组件、多语言与颜色主题切换）见 [`examples/react-demo`](../examples/react-demo/)。

### Vue 3

```vue
<template>
  <div ref="host" style="width:100%;height:360px" />
</template>

<script setup>
import { onMounted, onBeforeUnmount, ref } from 'vue';
const host = ref(null);
let cat;
onMounted(() => { cat = new window.VisitorCat({ target: host.value }); });
onBeforeUnmount(() => cat?.destroy());
</script>
```

---

## 🎯 样式与隔离

- SDK 的所有样式都在 `.visitorcat-root` 作用域下，**不会**影响宿主页面；宿主样式也不会渗入猫咪。
- 客服对话的样式全部以 `.visitorcat-chat` 前缀隔离（面板 / 气泡 / 弹出菜单都挂在 `<body>` 上），颜色通过 `--visitorcat-chat-*` CSS 变量驱动，可被宿主覆盖。
- 容器需要有自己的**宽高**（SDK 不设置尺寸，默认 `width/height: 100%` 继承容器）。
- 容器会获得 `role="img"` 与 `aria-label="VisitorCat — <皮肤名>"`，并在挂载时被清空原有内容。
- 可用 `className` 选项追加 class，或直接对 `#visitorcat` 写样式（背景、圆角、边框等）。
- 容器上会按状态切换这些 class，方便你做光标 / 高亮：`visitorcat-petting`（悬停猫头）、`visitorcat-orbit-enabled`、`visitorcat-orbit-dragging`、`visitorcat-draggable`（可拖动）、`visitorcat-dragging`（拖动中）。
- 开启 `draggable` 并拖动后，SDK 会在容器上写入内联样式（`position: fixed; left; top; width; height; z-index …`）。这些样式由 SDK 管理，`resetPosition()` / `destroy()` 会恢复挂载前的原始 `style` 属性。
- 开启 `transparent` 后，SDK 同样会用内联 `!important` 覆盖容器的背景 / 边框色 / 阴影 / 圆角 / 轮廓（见[透明模式](#-只显示角色透明模式)），`destroy()` 时逐项还原。

---

## ⚠️ 已知边界

- **单实例容器**：同一容器同时只应挂载一个实例；多个容器各自挂载是支持的。
- **WebGL 回退**：`mode: '3d'` 在无 WebGL 的环境会自动切到 2D；`dafeiyu` 皮肤始终为 2D。
- **自动播放策略**：`sound: true` 时，音频需用户首次交互后才会真正出声（Chrome / Safari 限制）。
- **移动端**：触摸会映射为鼠标左键，可正常摸头 / 点击；键盘事件需宿主通过 `keyEvent()` 转发。开启 `draggable` 后触屏可直接拖动（容器 `touch-action: none`，不会滚动页面）。
- **拖动会遮挡页面**：`draggable` 开启后猫是悬浮的，可能盖住宿主的按钮 / 链接。请为关键区域留白或提供归位入口。**`transparent` 开启时这个问题更隐蔽**——看不见的矩形命中区会无声拦截点击，务必让容器贴合猫的尺寸。
- **桌面端功能不变**：本 SDK 与 Tauri 桌面端共用同一套引擎源码，但完全独立打包，不引入任何 `@tauri-apps/*` 依赖。

---

## 🔨 从源码构建

```bash
npm install
npm run build:embed
# → examples/vanilla-demo/visitorcat-embed.js   单文件（CSS + three.js 已内联）
# → examples/vanilla-demo/package.json       可直接 npm publish 的包清单
```

本地预览：`python3 -m http.server 4173` 后打开 <http://127.0.0.1:4173/examples/vanilla-demo/>。

---

## 📄 License

MIT © VisitorCat Contributors. 与主仓库相同，见 [LICENSE](../LICENSE)。
