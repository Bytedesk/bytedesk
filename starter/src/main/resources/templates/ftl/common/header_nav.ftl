<!-- Header START -->
<#-- Normalize current language (needed before <header> for the lang class) -->
<#assign currentLang = 'zh-cn'>
<#if lang??>
	<#assign _lc = lang?lower_case>
	<#if _lc?index_of('zh-tw') == 0>
		<#assign currentLang = 'zh-tw'>
	<#elseif _lc?index_of('en') == 0>
		<#assign currentLang = 'en'>
	</#if>
</#if>
<#assign navLangClass = 'lang-' + currentLang>
<header class="navbar-light navbar-sticky bg-body shadow-sm fixed-top ${navLangClass}">
	<style>
		/*
		 * 导航栏排版修正：主题样式给 .navbar-nav .nav-link 设了 line-height:56px，
		 * 英文/繁体文案较长时会在该行高内换行，把整个 ul 撑高并挤乱右侧按钮。
		 * 这里强制导航项单行，并按语言收紧左右间距，保证一行放得下。
		 */
		header.navbar-sticky .navbar-nav .nav-link {
			white-space: nowrap;
		}
		/* 繁体/英文文案更长，收紧导航项左右间距 */
		header.navbar-sticky.lang-zh-tw .navbar,
		header.navbar-sticky.lang-en .navbar {
			--bs-navbar-nav-link-padding-x: 0.6rem;
		}
		/* 中屏（lg）下空间更紧，进一步收紧 */
		@media (min-width: 992px) and (max-width: 1199.98px) {
			header.navbar-sticky .navbar {
				--bs-navbar-nav-link-padding-x: 0.5rem;
			}
			header.navbar-sticky .navbar-nav .nav-link {
				font-size: 0.875rem;
			}
		}
	</style>
	<!-- Logo Nav START -->
	<nav class="navbar navbar-expand-lg">
		<div class="container">
			<!-- Logo START -->
			<#include "./macro/i18n.ftl" />
			<#-- Language prefix for links -->
			<#assign langPrefix = "">
			<#if lang?? && lang != "zh-CN">
				<#assign langPrefix = "/" + lang>
			</#if>

			<#-- External doc/pricing URLs should follow current language -->
			<#assign docBaseUrl = 'https://www.weiyuai.cn/docs/'>
			<#if currentLang == 'zh-cn'>
				<#assign docBaseUrl = 'https://www.weiyuai.cn/docs/zh-CN/'>
			<#elseif currentLang == 'zh-tw'>
				<#assign docBaseUrl = 'https://www.weiyuai.cn/docs/zh-TW/'>
			</#if>
			<#assign pricingUrl = docBaseUrl + 'docs/payment'>
			<#assign privateDeployUrl = docBaseUrl + 'docs/category/private-deployment'>
			<#assign helpCenterUrl = 'https://www.weiyuai.cn/helpcenter/df_org_uid_df_kb_hc_uid/index.html'>
			<#assign aiAgentDemoUrl = 'https://www.weiyuai.cn/demos/'>
			<#assign catDemoUrl = 'https://www.weiyuai.cn/catdemo/'>
			<#assign openBudyUrl = 'https://www.weiyuai.cn/openbudy/'>
			<#assign visitorDemoUrl = 'https://www.weiyuai.cn/reactdemo/'>
			<#assign githubUrl = 'https://github.com/Bytedesk/bytedesk'>
			<#assign giteeUrl = 'https://gitee.com/bytedesk/weiyu'>
			<#assign suiteAdminUrl = '/admin'>
			<#assign suiteAgentUrl = '/agent/chat'>
			<#assign suiteKbaseUrl = '/notebase'>
			<#assign suiteWorkflowUrl = '/workflow'>
			<#assign suiteCallcenterUrl = '/calladmin'>

			<!-- Logo START -->
			<a class="navbar-brand me-0" href="${langPrefix}/index.html" title="${(i18n['brand.title'])! '微语'}">
				<h1 class="h5">${(i18n['brand.title'])! '微语'}</h1>
			</a>
			<!-- Logo END -->

			<button class="navbar-toggler ms-auto d-lg-none" type="button"
				data-bs-toggle="collapse"
				data-bs-target="#navbarCollapse"
				aria-controls="navbarCollapse"
				aria-expanded="false"
				aria-label="${(i18n['nav.toggle'])! '切换导航'}">
				<span class="navbar-toggler-icon"></span>
			</button>

			<!-- Main navbar START -->
			<div class="navbar-collapse collapse" id="navbarCollapse">

				<!-- Nav Search END -->
				<ul class="navbar-nav navbar-nav-scroll ms-auto">

				<!-- Nav item: Home -->
				<li class="nav-item">
					<a class="nav-link active" href="${langPrefix}/index.html" id="homeMenu" aria-current="page" target="_blank"><@t key="nav.home">首页</@t></a>
				</li>
				
				<!-- Nav item 2 Course -->
				<li class="nav-item dropdown">
					<a class="nav-link dropdown-toggle" href="#" id="docsMenu" role="button" data-bs-toggle="dropdown" aria-expanded="false"><@t key="nav.docs">文档</@t></a>
					<ul class="dropdown-menu" aria-labelledby="docsMenu">
						<li><a class="dropdown-item" href="${docBaseUrl}" target="_blank"><@t key="nav.docs">文档</@t></a></li>
						<li><a class="dropdown-item" href="${helpCenterUrl}" target="_blank"><@t key="nav.helpcenter">帮助中心</@t></a></li>
						<li><a class="dropdown-item" href="${privateDeployUrl}" target="_blank"><@t key="nav.private.deploy">私有部署文档</@t></a></li>
						<li><a class="dropdown-item" href="${openBudyUrl}" target="_blank"><@t key="nav.openbudy">OpenBudy</@t></a></li>
					</ul>
				</li>

				<li class="nav-item dropdown"><a class="nav-link" href="${visitorDemoUrl}" target="_blank"><@t key="nav.visitor.demo">访客对接演示</@t></a></li>
				<li class="nav-item dropdown"><a class="nav-link" href="${aiAgentDemoUrl}" target="_blank"><@t key="nav.aiagent.demo">Agent客服演示</@t></a></li>
				<li class="nav-item dropdown"><a class="nav-link" href="${catDemoUrl}" target="_blank"><@t key="nav.cat.demo">二次元客服演示</@t></a></li>

				<!-- Nav item: More -->
				<li class="nav-item dropdown">
					<a class="nav-link dropdown-toggle" href="#" id="moreMenu" role="button" data-bs-toggle="dropdown" aria-expanded="false"><@t key="nav.more">更多</@t></a>
					<ul class="dropdown-menu" aria-labelledby="moreMenu">
						<li><a class="dropdown-item" href="${pricingUrl}" target="_blank"><@t key="nav.pricing">价格</@t></a></li>
						<li><a class="dropdown-item" href="https://www.weiyuai.cn/blog/df_org_uid_df_kb_bg_uid/index.html" target="_blank"><@t key="nav.blog">博客</@t></a></li>
						<li><a class="dropdown-item" href="${langPrefix}/pages/download.html" target="_blank"><@t key="nav.download">下载</@t></a></li>
						<li><a class="dropdown-item" href="${langPrefix}/pages/about.html" target="_blank"><@t key="nav.about">关于</@t></a></li>
					</ul>
				</li>
				<li class="nav-item dropdown">
					<a class="nav-link dropdown-toggle" href="#" id="suiteMenu" role="button" data-bs-toggle="dropdown" aria-expanded="false"><@t key="default.title">系统入口</@t></a>
					<ul class="dropdown-menu" aria-labelledby="suiteMenu">
						<li><a class="dropdown-item" href="${suiteAdminUrl}" target="_blank"><@t key="default.admin.title">管理后台</@t></a></li>
						<li><a class="dropdown-item" href="${suiteAgentUrl}" target="_blank"><@t key="default.agent.title">客服工作台</@t></a></li>
						<li><a class="dropdown-item" href="${suiteKbaseUrl}" target="_blank"><@t key="section.suite.item.kbase.title">企业知识库</@t></a></li>
						<li><a class="dropdown-item" href="${suiteWorkflowUrl}" target="_blank"><@t key="section.suite.item.workflow.title">工作流</@t></a></li>
						<li><a class="dropdown-item" href="${suiteCallcenterUrl}" target="_blank"><@t key="section.suite.item.callcenter.title">呼叫中心</@t></a></li>
					</ul>
				</li>
				<!-- Nav item 3 link-->
				<li class="nav-item dropdown">
					<a class="nav-link dropdown-toggle" href="#" id="repoMenu" role="button" data-bs-toggle="dropdown" aria-expanded="false"><@t key="nav.github">Github</@t></a>
					<ul class="dropdown-menu" aria-labelledby="repoMenu">
						<li><a class="dropdown-item" href="${githubUrl}" target="_blank">Github</a></li>
						<li><a class="dropdown-item" href="${giteeUrl}" target="_blank">Gitee</a></li>
					</ul>
				</li>				
				<!-- Language Switch Dropdown -->
				<li class="nav-item dropdown">
					<#-- Language switch label shows target language; highlight current in the list -->

					<#-- Toggle label: if current is English -> show 简体中文; otherwise show English -->
					<#assign langSwitchLabel = (currentLang == 'en')?string('简体中文', 'English')>

					<a class="nav-link dropdown-toggle" href="#" id="langMenu" data-current-lang="${currentLang}" data-bs-toggle="dropdown" aria-haspopup="true" aria-expanded="false">${langSwitchLabel}</a>
					<ul class="dropdown-menu dropdown-menu-end" aria-labelledby="langMenu">
						<li>
							<a class="dropdown-item ${(currentLang == 'zh-cn')?string('active','')}" href="#" data-lang="zh-CN" aria-current="${(currentLang == 'zh-cn')?string('true','false')}">简体中文<#if currentLang == 'zh-cn'> ✓</#if></a>
						</li>
						<li>
							<a class="dropdown-item ${(currentLang == 'zh-tw')?string('active','')}" href="#" data-lang="zh-TW" aria-current="${(currentLang == 'zh-tw')?string('true','false')}">繁體中文<#if currentLang == 'zh-tw'> ✓</#if></a>
						</li>
						<li>
							<a class="dropdown-item ${(currentLang == 'en')?string('active','')}" href="#" data-lang="en" aria-current="${(currentLang == 'en')?string('true','false')}">English<#if currentLang == 'en'> ✓</#if></a>
						</li>
					</ul>
				</li>
				</ul>
			</div>
			<!-- Main navbar END -->

			<!-- Dark mode options START -->
			<div class="dropdown">
				<button class="btn btn-light btn-sm lh-1 p-2 mb-0" id="bd-theme"
				type="button"
				aria-expanded="false"
				data-bs-toggle="dropdown"
				data-bs-display="static">
					<svg xmlns="http://www.w3.org/2000/svg" width="14" height="14" fill="currentColor" class="bi bi-circle-half fa-fw theme-icon-active" viewBox="0 0 16 16">
						<path d="M8 15A7 7 0 1 0 8 1v14zm0 1A8 8 0 1 1 8 0a8 8 0 0 1 0 16z"/>
						<use href="#"></use>
					</svg>
				</button>

				<ul class="dropdown-menu min-w-auto dropdown-menu-end" aria-labelledby="bd-theme">
					<li class="mb-1">
						<button type="button" class="dropdown-item d-flex align-items-center" data-bs-theme-value="light">
							<svg width="16" height="16" fill="currentColor" class="bi bi-brightness-high-fill fa-fw mode-switch me-1" viewBox="0 0 16 16">
								<path d="M12 8a4 4 0 1 1-8 0 4 4 0 0 1 8 0zM8 0a.5.5 0 0 1 .5.5v2a.5.5 0 0 1-1 0v-2A.5.5 0 0 1 8 0zm0 13a.5.5 0 0 1 .5.5v2a.5.5 0 0 1-1 0v-2A.5.5 0 0 1 8 13zm8-5a.5.5 0 0 1-.5.5h-2a.5.5 0 0 1 0-1h2a.5.5 0 0 1 .5.5zM3 8a.5.5 0 0 1-.5.5h-2a.5.5 0 0 1 0-1h2A.5.5 0 0 1 3 8zm10.657-5.657a.5.5 0 0 1 0 .707l-1.414 1.415a.5.5 0 1 1-.707-.708l1.414-1.414a.5.5 0 0 1 .707 0zm-9.193 9.193a.5.5 0 0 1 0 .707L3.05 13.657a.5.5 0 0 1-.707-.707l1.414-1.414a.5.5 0 0 1 .707 0zm9.193 2.121a.5.5 0 0 1-.707 0l-1.414-1.414a.5.5 0 0 1 .707-.707l1.414 1.414a.5.5 0 0 1 0 .707zM4.464 4.465a.5.5 0 0 1-.707 0L2.343 3.05a.5.5 0 1 1 .707-.707l1.414 1.414a.5.5 0 0 1 0 .708z"/>
								<use href="#"></use>
							</svg>Light
						</button>
					</li>
					<li class="mb-1">
						<button type="button" class="dropdown-item d-flex align-items-center" data-bs-theme-value="dark">
							<svg xmlns="http://www.w3.org/2000/svg" width="16" height="16" fill="currentColor" class="bi bi-moon-stars-fill fa-fw mode-switch me-1" viewBox="0 0 16 16">
								<path d="M6 .278a.768.768 0 0 1 .08.858 7.208 7.208 0 0 0-.878 3.46c0 4.021 3.278 7.277 7.318 7.277.527 0 1.04-.055 1.533-.16a.787.787 0 0 1 .81.316.733.733 0 0 1-.031.893A8.349 8.349 0 0 1 8.344 16C3.734 16 0 12.286 0 7.71 0 4.266 2.114 1.312 5.124.06A.752.752 0 0 1 6 .278z"/>
								<path d="M10.794 3.148a.217.217 0 0 1 .412 0l.387 1.162c.173.518.579.924 1.097 1.097l1.162.387a.217.217 0 0 1 0 .412l-1.162.387a1.734 1.734 0 0 0-1.097 1.097l-.387 1.162a.217.217 0 0 1-.412 0l-.387-1.162A1.734 1.734 0 0 0 9.31 6.593l-1.162-.387a.217.217 0 0 1 0-.412l1.162-.387a1.734 1.734 0 0 0 1.097-1.097l.387-1.162zM13.863.099a.145.145 0 0 1 .274 0l.258.774c.115.346.386.617.732.732l.774.258a.145.145 0 0 1 0 .274l-.774.258a1.156 1.156 0 0 0-.732.732l-.258.774a.145.145 0 0 1-.274 0l-.258-.774a1.156 1.156 0 0 0-.732-.732l-.774-.258a.145.145 0 0 1 0-.274l.774-.258c.346-.115.617-.386.732-.732L13.863.1z"/>
								<use href="#"></use>
							</svg>Dark
						</button>
					</li>
					<li>
						<button type="button" class="dropdown-item d-flex align-items-center active" data-bs-theme-value="auto">
							<svg xmlns="http://www.w3.org/2000/svg" width="16" height="16" fill="currentColor" class="bi bi-circle-half fa-fw mode-switch me-1" viewBox="0 0 16 16">
								<path d="M8 15A7 7 0 1 0 8 1v14zm0 1A8 8 0 1 1 8 0a8 8 0 0 1 0 16z"/>
								<use href="#"></use>
							</svg>Auto
						</button>
					</li>
				</ul>
			</div>
			<!-- Dark mode options END -->

			<!-- Signin button -->
			<div class="navbar-nav ms-3 d-none d-sm-block">
				<#include "./macro/i18n.ftl" />
				<button class="btn btn-sm btn-dark mb-0" onclick="window.open('https://www.weiyuai.cn/admin/?lang=${currentLang}')"><@t key="nav.admin">管理后台</@t></button>
				<#--  <button class="btn btn-sm btn-dark mb-0" onclick="window.open('https://www.weiyuai.cn/agent/?lang=${currentLang}')"><@t key="nav.agent">客服后台</@t></button>  -->
			</div>

		</div>
	</nav>
	<!-- Logo Nav END -->
</header>
<!-- Header END -->
