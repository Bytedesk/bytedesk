/*
 * @Author: jackning 270580156@qq.com
 * @Date: 2024-01-29 16:17:36
 * @LastEditors: jackning 270580156@qq.com
 * @LastEditTime: 2025-09-30 08:56:05
 * @Description: bytedesk.com https://github.com/Bytedesk/bytedesk
 *   Please be aware of the BSL license restrictions before installing Bytedesk IM – 
 *  selling, reselling, or hosting Bytedesk IM as a service is a breach of the terms and automatically terminates your rights under the license. 
 *  Business Source License 1.1: https://github.com/Bytedesk/bytedesk/blob/main/LICENSE 
 *  contact: 270580156@qq.com 
 * 
 * Copyright (c) 2025 by bytedesk.com, All Rights Reserved. 
 */
package com.bytedesk.starter.controller;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.ui.Model;
import org.springframework.core.io.ClassPathResource;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;

/**
 * Controller for "/".
 *
 * @author jackning
 */
@Slf4j
@Controller
public class PageRouteController {

    // @Value("${bytedesk.custom.show-demo:true}")
    // private Boolean showDemo;
    
    @Value("${bytedesk.custom.enabled:false}")
    private Boolean customEnabled;
    
    @Value("${bytedesk.custom.name:微语}")
    private String customName;
    
    @Value("${bytedesk.custom.logo:https://www.weiyuai.cn/logo.png}")
    private String customLogo;
    
    @Value("${bytedesk.custom.description:解决客户问题}")
    private String customDescription;

	@Value("${bytedesk.call.freeswitch.enabled:false}")
	private Boolean callFreeswitchEnabled;

	@Value("${bytedesk.custom.doc-url:https://www.weiyuai.cn/docs/zh-CN/}")
	private String docUrl;

	/**
	 * 微语首页
	 * http://127.0.0.1:9003
	 * http://127.0.0.1:9003/home
	 * 多语言支持:
	 * http://127.0.0.1:9003/zh-TW/index.html
	 * http://127.0.0.1:9003/en/index.html
	 */
	@GetMapping({ "/", "/home" })
	public String home(Model model) {
		// if (!showDemo) {
			prepareDefaultPageModel(model);
			return "default";
		// }
		// model.addAttribute("title", "微语");
		// model.addAttribute("chatUrl", "/chat/home");
		// return "home";
	}

	/**
	 * Multi-language static HTML support
	 * http://127.0.0.1:9003/zh-TW/index.html
	 * http://127.0.0.1:9003/en/index.html
	 * http://127.0.0.1:9003/zh-TW/features/team.html
	 * http://127.0.0.1:9003/en/pages/about.html
	 */
	@GetMapping({
		"/{lang:zh-CN|zh-TW|en}/index.html",
		"/{lang:zh-CN|zh-TW|en}/features/{feature:office|meet|scrm|team|ai|kbase|voc|ticket|workflow|kanban|callcenter|service|open|mcp|cli|skill}.html",
		"/{lang:zh-CN|zh-TW|en}/pages/{page:download|contact|about|privacy|terms|termshell|clipper|liangshibao}.html"
	})
	public String multiLanguageStaticPages(
			@PathVariable String lang,
			@PathVariable(required = false) String feature,
			@PathVariable(required = false) String page,
			Model model) {
		
		// if (!showDemo) {
		// 	prepareDefaultPageModel(model);
		// 	return "default";
		// }
		
		// Add lang to model for template processing
		model.addAttribute("lang", lang);
		
		// Load i18n properties for the specified language
		try {
			Map<String, String> i18nMap = loadI18nProperties(lang);
			if (i18nMap != null && !i18nMap.isEmpty()) {
				model.addAttribute("i18n", i18nMap);
			} else {
				model.addAttribute("i18n", new HashMap<String, String>());
			}
		} catch (Exception e) {
			log.error("Error loading i18n for language: {}", lang, e);
			model.addAttribute("i18n", new HashMap<String, String>());
		}
		
		// Return FreeMarker template path
		if (feature != null) {
			return "features/" + feature;
		} else if (page != null) {
			return "pages/" + page;
		} else {
			return "index";
		}
	}

	/**
	 * Root static HTML pages for zh-CN (default language)
	 * http://127.0.0.1:9003/index.html
	 * http://127.0.0.1:9003/features/team.html
	 * http://127.0.0.1:9003/pages/about.html
	 */
	@GetMapping({
		"/index.html",
		"/features/{feature:office|meet|scrm|team|ai|kbase|voc|ticket|workflow|kanban|callcenter|service|open|mcp|cli|skill}.html",
		"/pages/{page:download|contact|about|privacy|terms|termshell|clipper|liangshibao}.html"
	})
	public String rootStaticPages(
			@PathVariable(required = false) String feature,
			@PathVariable(required = false) String page,
			Model model) {
		
		// if (!showDemo) {
		// 	prepareDefaultPageModel(model);
		// 	return "default";
		// }
		
		// Default language is zh-CN
		model.addAttribute("lang", "zh-CN");
		
		// Load i18n properties for zh-CN
		try {
			Map<String, String> i18nMap = loadI18nProperties("zh-CN");
			if (i18nMap != null && !i18nMap.isEmpty()) {
				model.addAttribute("i18n", i18nMap);
			} else {
				model.addAttribute("i18n", new HashMap<String, String>());
			}
		} catch (Exception e) {
			log.error("Error loading i18n for zh-CN", e);
			model.addAttribute("i18n", new HashMap<String, String>());
		}
		
		// Return FreeMarker template path
		if (feature != null) {
			return "features/" + feature;
		} else if (page != null) {
			return "pages/" + page;
		} else {
			return "index";
		}
	}

	/**
	 * Multi-language /web support
	 * http://127.0.0.1:9003/web (默认简体中文)
	 * http://127.0.0.1:9003/web/zh-CN
	 * http://127.0.0.1:9003/web/zh-TW
	 * http://127.0.0.1:9003/web/en
	 */
	@GetMapping({
		"/web",
		"/web/{lang:zh-CN|zh-TW|en}"
	})
	public String web(
			@PathVariable(required = false) String lang,
			Model model) {
		try {
			// if (!showDemo) {
			// 	prepareDefaultPageModel(model);
			// 	return "default";
			// }
			
			// Set default language if not specified
			if (lang == null || lang.isEmpty()) {
				lang = "zh-CN";
			}
			
			log.info("Loading /web for language: {}", lang);
			
			// Add lang to model
			model.addAttribute("lang", lang);
			
			// Load i18n properties for the specified language
			try {
				Map<String, String> i18nMap = loadI18nProperties(lang);
				if (i18nMap != null && !i18nMap.isEmpty()) {
					model.addAttribute("i18n", i18nMap);
					log.info("Successfully loaded {} i18n entries for language: {}", i18nMap.size(), lang);
				} else {
					log.warn("No i18n entries loaded for language: {}, using empty map", lang);
					model.addAttribute("i18n", new HashMap<String, String>());
				}
			} catch (Exception e) {
				log.error("Error loading i18n for language: {}, using empty map", lang, e);
				model.addAttribute("i18n", new HashMap<String, String>());
			}
			
			return "index";
		} catch (Exception e) {
			log.error("Error in web() method for lang: {}", lang, e);
			throw e;
		}
	}

	/**
	 * docusaurus 文档
	 * 支持多语言路径：/docs, /docs/zh-CN, /docs/zh-TW
	 * http://127.0.0.1:9003/docs
	 */
	@GetMapping({
		"/docs",
		"/docs/",
		"/docs/{lang:zh-CN|zh-TW}",
		"/docs/{lang:zh-CN|zh-TW}/",
		"/docs/{path:[^\\.]*}",
		"/docs/{path:[^\\.]*}/{path2:[^\\.]*}",
		"/docs/{lang:zh-CN|zh-TW}/{path:[^\\.]*}",
		"/docs/{lang:zh-CN|zh-TW}/{path:[^\\.]*}/{path2:[^\\.]*}",
		"/docs/{path:[^\\.]*}/{path2:[^\\.]*}/{path3:[^\\\\.]*}",
		"/docs/{path:[^\\.]*}/{path2:[^\\.]*}/{path3:[^\\\\.]*}/{path4:[^\\\\\\\\.]*}",
		"/docs/{path:[^\\.]*}/{path2:[^\\.]*}/{path3:[^\\\\.]*}/{path4:[^\\\\\\\\.]*}/{path5:[^\\\\\\\\\\\\\\\\.]*}",
	})
	public String docs(
			@PathVariable(required = false) String lang,
			@PathVariable(required = false) String path,
			@PathVariable(required = false) String path2) {
		return "redirect:" + resolveDocUrl(lang);
	}

	private String resolveDocUrl(String lang) {
		String configuredDocUrl = (docUrl == null || docUrl.isBlank())
				? "https://www.weiyuai.cn/docs/zh-CN/"
				: docUrl;

		if ("zh-TW".equals(lang)) {
			return configuredDocUrl.replace("/zh-CN/", "/zh-TW/");
		}
		if ("zh-CN".equals(lang)) {
			return configuredDocUrl.replace("/zh-TW/", "/zh-CN/");
		}
		return configuredDocUrl;
	}

	/**
	 * apidocs 文档
	 * 支持多语言路径：/apidocs, /apidocs/zh-CN, /apidocs/zh-TW
	 * http://127.0.0.1:9003/apidocs
	 */
	@GetMapping({
		"/apidocs",
		"/apidocs/",
		"/apidocs/{lang:zh-CN|zh-TW}",
		"/apidocs/{lang:zh-CN|zh-TW}/",
		"/apidocs/{path:[^\\.]*}",
		"/apidocs/{path:[^\\.]*}/{path2:[^\\.]*}",
		"/apidocs/{lang:zh-CN|zh-TW}/{path:[^\\.]*}",
		"/apidocs/{lang:zh-CN|zh-TW}/{path:[^\\.]*}/{path2:[^\\.]*}",
		"/apidocs/{path:[^\\.]*}/{path2:[^\\.]*}/{path3:[^\\\\.]*}",
		"/apidocs/{path:[^\\.]*}/{path2:[^\\.]*}/{path3:[^\\\\.]*}/{path4:[^\\\\\\\\.]*}",
		"/apidocs/{path:[^\\.]*}/{path2:[^\\.]*}/{path3:[^\\\\.]*}/{path4:[^\\\\\\\\.]*}/{path5:[^\\\\\\\\\\\\\\\\.]*}",
	})
	public String apidocs(
			@PathVariable(required = false) String lang,
			@PathVariable(required = false) String path,
			@PathVariable(required = false) String path2) {

		return "redirect:https://www.weiyuai.cn/apidocs/";

		// 如果指定了语言，则使用对应语言的入口页面
		// if (lang != null) {
		// 	return "forward:/apidocs/" + lang + "/index.html";
		// }
		// // 默认使用英文入口页面
		// return "forward:/apidocs/index.html";
	}

	/**
	 * admin
	 * 管理后台
	 * http://127.0.0.1:9003/admin
	 */
	@GetMapping({
			"/admin",
			"/admin/",
			"/admin/{path:[^\\.]*}",
			"/admin/{path:[^\\.]*}/{path2:[^\\.]*}",
			"/admin/{path:[^\\.]*}/{path2:[^\\.]*}/{path3:[^\\.]*}",
			"/admin/{path:[^\\.]*}/{path2:[^\\.]*}/{path3:[^\\.]*}/{path4:[^\\.]*}"
		})
	public String admin() {
		return "forward:/admin/index.html"; // 默认路径
	}

	/**
	 * agent
	 * web聊天/客服端
	 * http://127.0.0.1:9003/agent
	 */
	@GetMapping({
			"/agent",
			"/agent/",
			"/agent/{path:[^\\.]*}",
			"/agent/{path:[^\\.]*}/{path2:[^\\.]*}",
			"/agent/{path:[^\\.]*}/{path2:[^\\.]*}/{path3:[^\\.]*}",
			"/agent/{path:[^\\.]*}/{path2:[^\\.]*}/{path3:[^\\.]*}/{path4:[^\\.]*}"
		})
	public String agent(@PathVariable(required = false) String path) {
		return "forward:/agent/index.html"; // 默认路径
	}

	/**
	 * agenth5
	 * h5 web聊天/客服端
	 * http://127.0.0.1:9003/agenth5
	 */
	@GetMapping({
			"/agenth5",
			"/agenth5/",
			"/agenth5/{path:[^\\.]*}",
			"/agenth5/{path:[^\\.]*}/{path2:[^\\.]*}",
			"/agenth5/{path:[^\\.]*}/{path2:[^\\.]*}/{path3:[^\\.]*}",
			"/agenth5/{path:[^\\.]*}/{path2:[^\\.]*}/{path3:[^\\.]*}/{path4:[^\\.]*}"
		})
	public String agenth5(@PathVariable(required = false) String path) {
		return "forward:/agenth5/index.html"; // 默认路径
	}

	/**
	 * visitor
	 * 访客对话窗口
	 * http://127.0.0.1:9003/chat/demo
	 */
	// 特定的chat/demo路径，放在通用chat路径之前
	@GetMapping("/chat/demo")
	public String chatDemo(Model model) {
		// if (!showDemo) {
		// 	prepareDefaultPageModel(model);
		// 	return "default";
		// }
		return "forward:/chat/index.html"; // 默认路径
	}

	@GetMapping({
			"/chat",
			"/chat/",
			"/chat/{path:[^\\.]*}",
			"/chat/{path:[^\\.]*}/{path2:[^\\.]*}",
			"/chat/{path:[^\\.]*}/{path2:[^\\.]*}/{path3:[^\\.]*}",
			"/chat/{path:[^\\.]*}/{path2:[^\\.]*}/{path3:[^\\.]*}/{path4:[^\\.]*}"
		})
	public String chat() {
		return "forward:/chat/index.html";
	}

	// http://127.0.0.1:9003/iframe
	@GetMapping("/iframe")
	public String iframe() {
		return "forward:/chat/iframe.html";
	}

	@GetMapping({
			"/ticket",
			"/ticket/",
			"/ticket/{path:[^\\.]*}",
			"/ticket/{path:[^\\.]*}/{path2:[^\\.]*}",
			"/ticket/{path:[^\\.]*}/{path2:[^\\.]*}/{path3:[^\\.]*}",
			"/ticket/{path:[^\\.]*}/{path2:[^\\.]*}/{path3:[^\\.]*}/{path4:[^\\.]*}"
		})
	public String ticket() {
		return "forward:/ticket/index.html";
	}

	@GetMapping({
			"/webrtc",
			"/webrtc/",
			"/webrtc/{path:[^\\.]*}",
			"/webrtc/{path:[^\\.]*}/{path2:[^\\.]*}",
			"/webrtc/{path:[^\\.]*}/{path2:[^\\.]*}/{path3:[^\\.]*}",
			"/webrtc/{path:[^\\.]*}/{path2:[^\\.]*}/{path3:[^\\.]*}/{path4:[^\\.]*}"
		})
	public String video() {
		return "forward:/webrtc/index.html";
	}

	@GetMapping({
			"/voc",
			"/voc/",
			"/voc/{path:[^\\.]*}",
			"/voc/{path:[^\\.]*}/{path2:[^\\.]*}",
			"/voc/{path:[^\\.]*}/{path2:[^\\.]*}/{path3:[^\\.]*}",
			"/voc/{path:[^\\.]*}/{path2:[^\\.]*}/{path3:[^\\.]*}/{path4:[^\\.]*}"
		})
	public String voc() {
		return "forward:/voc/index.html";
	}

	// http://127.0.0.1:9003/workflow
	@GetMapping({
			"/workflow",
			"/workflow/",
			"/workflow/{path:[^\\.]*}",
			"/workflow/{path:[^\\.]*}/{path2:[^\\.]*}",
			"/workflow/{path:[^\\.]*}/{path2:[^\\.]*}/{path3:[^\\.]*}",
			"/workflow/{path:[^\\.]*}/{path2:[^\\.]*}/{path3:[^\\.]*}/{path4:[^\\.]*}"
		})
	public String workflow(@PathVariable(required = false) String path,
			@PathVariable(required = false) String path2) {
		return "forward:/workflow/index.html"; // 默认路径
	}

	/**
	 * notebase - React SPA
	 * http://127.0.0.1:9003/notebase/spaces
	 * 
	 * 注意：
	 * 1. 静态资源请求（包含.的路径）会被 Spring 的资源处理器处理
	 * 2. 其他所有路径都转发到 index.html，由 React Router 处理
	 */
	@GetMapping({
			"/notebase",
			"/notebase/",
			"/notebase/{path:[^\\.]*}",
			"/notebase/{path:[^\\.]*}/{path2:[^\\.]*}",
			"/notebase/{path:[^\\.]*}/{path2:[^\\.]*}/{path3:[^\\.]*}",
			"/notebase/{path:[^\\.]*}/{path2:[^\\.]*}/{path3:[^\\.]*}/{path4:[^\\.]*}"
	})
	public String notebase(@PathVariable(required = false) String path,
			@PathVariable(required = false) String path2) {
		return "forward:/notebase/index.html";
	}

	/**
	 * kanban
	 * 看板
	 * http://127.0.0.1:9003/kanban
	 */
	@GetMapping({
			"/kanban",
			"/kanban/",
			"/kanban/{path:[^\\.]*}",
			"/kanban/{path:[^\\.]*}/{path2:[^\\.]*}",
			"/kanban/{path:[^\\.]*}/{path2:[^\\.]*}/{path3:[^\\.]*}",
			"/kanban/{path:[^\\.]*}/{path2:[^\\.]*}/{path3:[^\\.]*}/{path4:[^\\.]*}"
	})
	public String kanban(@PathVariable(required = false) String path,
			@PathVariable(required = false) String path2) {
		return "forward:/kanban/index.html";
	}

	/**
	 * datascreen
	 * 数据大屏
	 * http://127.0.0.1:9003/datascreen
	 */
	@GetMapping({
			"/datascreen",
			"/datascreen/",
			"/datascreen/{path:[^\\.]*}",
			"/datascreen/{path:[^\\.]*}/{path2:[^\\.]*}",
			"/datascreen/{path:[^\\.]*}/{path2:[^\\.]*}/{path3:[^\\.]*}",
			"/datascreen/{path:[^\\.]*}/{path2:[^\\.]*}/{path3:[^\\.]*}/{path4:[^\\.]*}"
	})
	public String datascreen(@PathVariable(required = false) String path,
			@PathVariable(required = false) String path2) {
		return "forward:/datascreen/index.html";
	}

	/**
	 * demos
	 * 演示页面
	 * http://127.0.0.1:9003/demos
	 */
	@GetMapping({
			"/demos",
			"/demos/",
			"/demos/{path:[^\\.]*}",
			"/demos/{path:[^\\.]*}/{path2:[^\\.]*}",
			"/demos/{path:[^\\.]*}/{path2:[^\\.]*}/{path3:[^\\.]*}",
			"/demos/{path:[^\\.]*}/{path2:[^\\.]*}/{path3:[^\\.]*}/{path4:[^\\.]*}"
	})
	public String demos() {
		return "forward:/demos/index.html";
	}

	@GetMapping({
			"/reactdemo",
			"/reactdemo/",
			"/reactdemo/{path:[^\\.]*}",
			"/reactdemo/{path:[^\\.]*}/{path2:[^\\.]*}",
			"/reactdemo/{path:[^\\.]*}/{path2:[^\\.]*}/{path3:[^\\.]*}",
			"/reactdemo/{path:[^\\.]*}/{path2:[^\\.]*}/{path3:[^\\.]*}/{path4:[^\\.]*}"
	})
	public String reactdemo(@PathVariable(required = false) String path,
			@PathVariable(required = false) String path2) {
		return "forward:/reactdemo/index.html";
	}

	@GetMapping({
			"/forum",
			"/forum/",
			"/forum/{path:[^\\.]*}",
			"/forum/{path:[^\\.]*}/{path2:[^\\.]*}",
			"/forum/{path:[^\\.]*}/{path2:[^\\.]*}/{path3:[^\\.]*}",
			"/forum/{path:[^\\.]*}/{path2:[^\\.]*}/{path3:[^\\.]*}/{path4:[^\\.]*}"
	})
	public String forum(@PathVariable(required = false) String path,
			@PathVariable(required = false) String path2) {
		return "forward:/forum/index.html";
	}

	@GetMapping({
			"/call",
			"/call/",
			"/call/{path:[^\\.]*}",
			"/call/{path:[^\\.]*}/{path2:[^\\.]*}",
			"/call/{path:[^\\.]*}/{path2:[^\\.]*}/{path3:[^\\.]*}",
			"/call/{path:[^\\.]*}/{path2:[^\\.]*}/{path3:[^\\.]*}/{path4:[^\\.]*}"
		})
	public String call() {
		return "forward:/call/index.html";
	}

	@GetMapping({
			"/calladmin",
			"/calladmin/",
			"/calladmin/{path:[^\\.]*}",
			"/calladmin/{path:[^\\.]*}/{path2:[^\\.]*}",
			"/calladmin/{path:[^\\.]*}/{path2:[^\\.]*}/{path3:[^\\.]*}",
			"/calladmin/{path:[^\\.]*}/{path2:[^\\.]*}/{path3:[^\\.]*}/{path4:[^\\.]*}"
		})
	public String ippbx() {
		return "forward:/calladmin/index.html";
	}

	@GetMapping({
			"/meetadmin",
			"/meetadmin/",
			"/meetadmin/{path:[^\\.]*}",
			"/meetadmin/{path:[^\\.]*}/{path2:[^\\.]*}",
			"/meetadmin/{path:[^\\.]*}/{path2:[^\\.]*}/{path3:[^\\.]*}",
			"/meetadmin/{path:[^\\.]*}/{path2:[^\\.]*}/{path3:[^\\.]*}/{path4:[^\\.]*}"
		})
	public String meetAdmin() {
		return "forward:/meetadmin/index.html";
	}

	@GetMapping({
			"/qualityadmin",
			"/qualityadmin/",
			"/qualityadmin/{path:[^\\.]*}",
			"/qualityadmin/{path:[^\\.]*}/{path2:[^\\.]*}",
			"/qualityadmin/{path:[^\\.]*}/{path2:[^\\.]*}/{path3:[^\\.]*}",
			"/qualityadmin/{path:[^\\.]*}/{path2:[^\\.]*}/{path3:[^\\.]*}/{path4:[^\\.]*}"
		})
	public String qualityAdmin() {
		return "forward:/qualityadmin/index.html";
	}

	@GetMapping({
			"/kanbanadmin",
			"/kanbanadmin/",
			"/kanbanadmin/{path:[^\\.]*}",
			"/kanbanadmin/{path:[^\\.]*}/{path2:[^\\.]*}",
			"/kanbanadmin/{path:[^\\.]*}/{path2:[^\\.]*}/{path3:[^\\.]*}",
			"/kanbanadmin/{path:[^\\.]*}/{path2:[^\\.]*}/{path3:[^\\.]*}/{path4:[^\\.]*}"
		})
	public String kanbanAdmin() {
		return "forward:/kanbanadmin/index.html";
	}

	@GetMapping({
			"/meet",
			"/meet/",
			"/meet/{path:[^\\.]*}",
			"/meet/{path:[^\\.]*}/{path2:[^\\.]*}",
			"/meet/{path:[^\\.]*}/{path2:[^\\.]*}/{path3:[^\\.]*}",
			"/meet/{path:[^\\.]*}/{path2:[^\\.]*}/{path3:[^\\.]*}/{path4:[^\\.]*}"
		})
	public String meet() {
		return "forward:/meet/index.html";
	}

	/**
	 * remote
	 * 远程协助/远程控制
	 * http://127.0.0.1:9003/remote
	 */
	@GetMapping({ 
		"/remote", 
		"/remote/", 
		"/remote/{path:[^\\.]*}",
		"/remote/{path:[^\\.]*}/{path2:[^\\.]*}",
		"/remote/{path:[^\\.]*}/{path2:[^\\.]*}/{path3:[^\\.]*}",
		"/remote/{path:[^\\.]*}/{path2:[^\\.]*}/{path3:[^\\.]*}/{path4:[^\\.]*}",
	})
	public String remote() {
		return "forward:/remote/index.html";
	}

	/**
	 * office
	 * 微语文档 web 版（frontend/office 构建产物，见 frontend/office/cicd/scripts/build-open.sh）
	 * http://127.0.0.1:9003/office
	 */
	@GetMapping("/office")
	public String office() {
		// 重定向到带斜杠路径：index.html 中资源为相对路径（./assets/...），
		// 无斜杠时浏览器会以根目录为基准解析，导致模块脚本 404（MIME 错误）
		return "redirect:/office/";
	}

	/**
	 * office 子路由（SPA 内部跳转），转发到 office/index.html
	 */
	@GetMapping({
			"/office/",
			"/office/{path:[^\\.]*}",
			"/office/{path:[^\\.]*}/{path2:[^\\.]*}",
			"/office/{path:[^\\.]*}/{path2:[^\\.]*}/{path3:[^\\.]*}",
			"/office/{path:[^\\.]*}/{path2:[^\\.]*}/{path3:[^\\.]*}/{path4:[^\\.]*}"
		})
	public String officePath() {
		return "forward:/office/index.html"; // 默认路径
	}

	/**
	 * Features pages - support both with and without /features/ prefix
	 * For dynamic FTL template rendering (non-.html requests)
	 * http://127.0.0.1:9003/meet
	 * http://127.0.0.1:9003/features/office
	 */
	@GetMapping({ 
		"/{feature:meet|scrm|team|ai|kbase|voc|ticket|workflow|kanban|callcenter|service|open|mcp|cli|skill}",
		"/features/{feature:office|meet|scrm|team|ai|kbase|voc|ticket|workflow|kanban|callcenter|service|open|mcp|cli|skill}"
	})
	public String handleFeatureRoutes(
			@PathVariable(required = false) String feature, 
			Model model) {
		// if (!showDemo) {
		// 	prepareDefaultPageModel(model);
		// 	return "default";
		// }
		
		return "features/" + feature;
	}

	/**
	 * Video Conferencing page has been merged into Meet page (微语会议).
	 * Keep old video links working via redirect.
	 * http://127.0.0.1:9003/features/video.html -> /features/meet.html
	 * http://127.0.0.1:9003/video -> /features/meet.html
	 * http://127.0.0.1:9003/en/features/video.html -> /en/features/meet.html
	 */
	@GetMapping({
		"/features/video.html",
		"/features/video",
		"/video"
	})
	public String videoRedirect() {
		return "redirect:/features/meet.html";
	}

	@GetMapping("/{lang:zh-CN|zh-TW|en}/features/video.html")
	public String videoRedirectWithLang(@PathVariable String lang) {
		return "redirect:/" + lang + "/features/meet.html";
	}

	/**
	 * Pages - support both with and without /pages/ prefix
	 * For dynamic FTL template rendering (non-.html requests)
	 * http://127.0.0.1:9003/download
	 * http://127.0.0.1:9003/pages/download
	 */
	@GetMapping({ 
		"/{page:download|contact|about|privacy|terms|termshell|clipper|liangshibao}", 
		"/pages/{page:download|contact|about|privacy|terms|termshell|clipper|liangshibao}"
	})
	public String handlePageRoutes(@PathVariable String page, Model model) {
		// if (!showDemo) {
		// 	prepareDefaultPageModel(model);
		// 	return "default";
		// }
		return "pages/" + page;
	}

	private void prepareDefaultPageModel(Model model) {
		if (customEnabled) {
			model.addAttribute("customName", customName);
			model.addAttribute("customLogo", customLogo);
			model.addAttribute("customDescription", customDescription);
		}

		model.addAttribute("callFreeswitchEnabled", Boolean.TRUE.equals(callFreeswitchEnabled));

		String resolvedLang = normalizeLang(LocaleContextHolder.getLocale());
		model.addAttribute("lang", resolvedLang);

		Map<String, String> i18nMap = loadI18nProperties(resolvedLang);
		model.addAttribute("i18n", i18nMap.isEmpty() ? new HashMap<String, String>() : i18nMap);
	}

	private String normalizeLang(Locale locale) {
		if (locale == null) {
			return "zh-CN";
		}

		String languageTag = locale.toLanguageTag();
		if (languageTag == null || languageTag.isBlank()) {
			return "zh-CN";
		}

		String normalized = languageTag.replace('_', '-');
		if (normalized.equalsIgnoreCase("zh") || normalized.equalsIgnoreCase("zh-CN")) {
			return "zh-CN";
		}
		if (normalized.equalsIgnoreCase("zh-TW") || normalized.equalsIgnoreCase("zh-HK") || normalized.equalsIgnoreCase("zh-Hant")) {
			return "zh-TW";
		}
		if (normalized.toLowerCase().startsWith("en")) {
			return "en";
		}

		return "zh-CN";
	}

	/**
	 * Helper method to load i18n properties for a given language
	 */
	private Map<String, String> loadI18nProperties(String lang) {
		Map<String, String> i18nMap = new HashMap<>();
		try {
			String resourcePath = "templates/ftl/i18n/messages_" + lang + ".properties";
			ClassPathResource resource = new ClassPathResource(resourcePath);
			
			if (resource.exists()) {
				try (InputStream is = resource.getInputStream();
					 InputStreamReader reader = new InputStreamReader(is, StandardCharsets.UTF_8)) {
					Properties props = new Properties();
					props.load(reader);
					for (String name : props.stringPropertyNames()) {
						i18nMap.put(name, props.getProperty(name));
					}
					log.info("Loaded {} i18n properties for language: {}", i18nMap.size(), lang);
				}
			} else {
				log.warn("i18n file not found: {}", resourcePath);
			}
		} catch (Exception e) {
			log.error("Failed to load i18n properties for language: {}", lang, e);
		}
		return i18nMap;
	}

}
