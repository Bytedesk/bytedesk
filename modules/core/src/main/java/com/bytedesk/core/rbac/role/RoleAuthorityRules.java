package com.bytedesk.core.rbac.role;

import java.util.Set;

import org.springframework.util.StringUtils;

/**
 * Centralized RBAC role/authority rules used by RoleInitializer,
 * RoleEventListener, and RoleRestService.
 */
public final class RoleAuthorityRules {

    private RoleAuthorityRules() {
    }

    // kbase read permission prefixes (modules/kbase)
    // Keep as literals to avoid core -> kbase module dependency.
    public static final String KBASE_PREFIX = "KBASE_";
    public static final String ARTICLE_PREFIX = "ARTICLE_";
    public static final String MATERIAL_PREFIX = "MATERIAL_";
    public static final String TABOO_PREFIX = "TABOO_";
    public static final String TABOO_MESSAGE_PREFIX = "TABOO_MESSAGE_";
    public static final String QUICK_REPLY_PREFIX = "QUICK_REPLY_";
    public static final String AUTO_REPLY_KEYWORD_PREFIX = "AUTO_REPLY_KEYWORD_";
    public static final String AUTO_REPLY_FIXED_PREFIX = "AUTO_REPLY_FIXED_";
    public static final String WEBSITE_PREFIX = "WEBSITE_";
    public static final String FILE_PREFIX = "FILE_";
    public static final String CHUNK_PREFIX = "CHUNK_";
    public static final String TEXT_PREFIX = "TEXT_";
    public static final String FAQ_PREFIX = "FAQ_";
    public static final String WEBPAGE_PREFIX = "WEBPAGE_";
    public static final String COMMENT_PREFIX = "COMMENT_";
    public static final String KBASE_STATISTIC_PREFIX = "KBASE_STATISTIC_"; // enterprise/kbase

    public static final Set<String> KBASE_READ_PREFIXES = Set.of(
            KBASE_PREFIX,
            ARTICLE_PREFIX,
            MATERIAL_PREFIX,
            TABOO_PREFIX,
            TABOO_MESSAGE_PREFIX,
            QUICK_REPLY_PREFIX,
            AUTO_REPLY_KEYWORD_PREFIX,
            AUTO_REPLY_FIXED_PREFIX,
            WEBSITE_PREFIX,
            FILE_PREFIX,
            CHUNK_PREFIX,
            TEXT_PREFIX,
            FAQ_PREFIX,
            WEBPAGE_PREFIX,
            COMMENT_PREFIX,
            KBASE_STATISTIC_PREFIX);

    public static final String SETTINGS_CREATE = "SETTINGS_CREATE";
    public static final String SETTINGS_UPDATE = "SETTINGS_UPDATE";
    public static final String SETTINGS_READ = "SETTINGS_READ";
    public static final String SETTINGS_DELETE = "SETTINGS_DELETE";
    public static final String SETTINGS_EXPORT = "SETTINGS_EXPORT";

    // 登录/改密审计日志权限（modules/core login_log）。仅超级管理员可用，
    // ROLE_ADMIN 默认集不包含，由 isAdminExcludedPermission 统一排除。
    // Keep as literals to avoid core -> login_log 包循环依赖。
    public static final String LOGIN_LOG_READ = "LOGIN_LOG_READ";
    public static final String LOGIN_LOG_EXPORT = "LOGIN_LOG_EXPORT";

    // core (modules/core)
    // Keep as literals to avoid spreading string values across the codebase.
    public static final String USER_READ = "USER_READ";
    public static final String USER_UPDATE = "USER_UPDATE";

    // connection (modules/core) 在线状态/连接查询（桌面端 presence 接口）
    public static final String CONNECTION_READ = "CONNECTION_READ";

    // black (modules/core) 黑名单（桌面端登录/会话前黑名单校验接口）
    public static final String BLACK_READ = "BLACK_READ";
    public static final String BLACK_CREATE = "BLACK_CREATE";
    public static final String BLACK_UPDATE = "BLACK_UPDATE";
    public static final String BLACK_DELETE = "BLACK_DELETE";

    public static final String MESSAGE_READ = "MESSAGE_READ";
    public static final String MESSAGE_CREATE = "MESSAGE_CREATE";

    public static final String THREAD_READ = "THREAD_READ";
    public static final String THREAD_CREATE = "THREAD_CREATE";
    public static final String THREAD_UPDATE = "THREAD_UPDATE";

    public static final String ORGANIZATION_CREATE = "ORGANIZATION_CREATE";
    public static final String ORGANIZATION_READ = "ORGANIZATION_READ";
    public static final String ORGANIZATION_UPDATE = "ORGANIZATION_UPDATE";

    public static final String MEMBER_READ = "MEMBER_READ";
    public static final String MEMBER_UPDATE = "MEMBER_UPDATE";

    public static final String GROUP_READ = "GROUP_READ";
    public static final String GROUP_CREATE = "GROUP_CREATE";
    public static final String GROUP_UPDATE = "GROUP_UPDATE";
    public static final String GROUP_DELETE = "GROUP_DELETE";

    public static final String DEPARTMENT_READ = "DEPARTMENT_READ";

    // calendar (modules/core)
    public static final String CALENDAR_READ = "CALENDAR_READ";
    public static final String CALENDAR_CREATE = "CALENDAR_CREATE";
    public static final String CALENDAR_UPDATE = "CALENDAR_UPDATE";
    public static final String CALENDAR_DELETE = "CALENDAR_DELETE";
    public static final String CALENDAR_EXPORT = "CALENDAR_EXPORT";

    // task (modules/core)
    public static final String TASK_READ = "TASK_READ";
    public static final String TASK_CREATE = "TASK_CREATE";
    public static final String TASK_UPDATE = "TASK_UPDATE";
    public static final String TASK_DELETE = "TASK_DELETE";
    public static final String TASK_EXPORT = "TASK_EXPORT";

    // task_list (modules/core)
    public static final String TASK_LIST_READ = "TASK_LIST_READ";
    public static final String TASK_LIST_CREATE = "TASK_LIST_CREATE";
    public static final String TASK_LIST_UPDATE = "TASK_LIST_UPDATE";
    public static final String TASK_LIST_DELETE = "TASK_LIST_DELETE";
    public static final String TASK_LIST_EXPORT = "TASK_LIST_EXPORT";

    // task_comment (modules/core)
    public static final String TASK_COMMENT_READ = "TASK_COMMENT_READ";
    public static final String TASK_COMMENT_CREATE = "TASK_COMMENT_CREATE";
    public static final String TASK_COMMENT_UPDATE = "TASK_COMMENT_UPDATE";
    public static final String TASK_COMMENT_DELETE = "TASK_COMMENT_DELETE";
    public static final String TASK_COMMENT_EXPORT = "TASK_COMMENT_EXPORT";

    // ticket (modules/ticket)
    // Keep as literals to avoid core -> ticket module dependency.
    public static final String TICKET_READ = "TICKET_READ";
    public static final String TICKET_CREATE = "TICKET_CREATE";
    public static final String TICKET_UPDATE = "TICKET_UPDATE";
    public static final String TICKET_DELETE = "TICKET_DELETE";

    // ticket category (modules/ticket)
    // Keep as literals to avoid core -> ticket module dependency.
    public static final String CATEGORY_READ = "CATEGORY_READ";
    public static final String CATEGORY_CREATE = "CATEGORY_CREATE";
    public static final String CATEGORY_UPDATE = "CATEGORY_UPDATE";
    public static final String CATEGORY_DELETE = "CATEGORY_DELETE";

    // room (modules/meet)
    public static final String ROOM_READ = "ROOM_READ";
    public static final String ROOM_CREATE = "ROOM_CREATE";
    public static final String ROOM_UPDATE = "ROOM_UPDATE";
    public static final String ROOM_DELETE = "ROOM_DELETE";

    // notification (modules/notification)
    public static final String NOTIFICATION_READ = "NOTIFICATION_READ";
    public static final String NOTIFICATION_CREATE = "NOTIFICATION_CREATE";
    public static final String NOTIFICATION_UPDATE = "NOTIFICATION_UPDATE";
    public static final String NOTIFICATION_DELETE = "NOTIFICATION_DELETE";
    public static final String NOTIFICATION_EXPORT = "NOTIFICATION_EXPORT";

    // message_leave (modules/service)
    // Keep as literals to avoid core -> service module dependency.
    public static final String MESSAGE_LEAVE_READ = "MESSAGE_LEAVE_READ";
    public static final String MESSAGE_LEAVE_UPDATE = "MESSAGE_LEAVE_UPDATE";

    // message_rating (modules/service)
    // Keep as literals to avoid core -> service module dependency.
    public static final String MESSAGE_RATING_READ = "MESSAGE_RATING_READ";
    public static final String MESSAGE_RATING_UPDATE = "MESSAGE_RATING_UPDATE";

    // agent (modules/service)
    // Keep as literals to avoid core -> service module dependency.
    public static final String AGENT_READ = "AGENT_READ";
    public static final String AGENT_UPDATE = "AGENT_UPDATE";
    public static final String AGENT_SEAT_READ = "AGENT_SEAT_READ";

    // agent_status (modules/service)
    // Keep as literals to avoid core -> service module dependency.
    public static final String AGENT_STATUS_READ = "AGENT_STATUS_READ";
    public static final String AGENT_STATUS_CREATE = "AGENT_STATUS_CREATE";
    // 
    public static final String AGENT_SETTINGS_READ = "AGENT_SETTINGS_READ";
    public static final String AGENT_SETTINGS_UPDATE = "AGENT_SETTINGS_UPDATE";

    // enterprise/call
    public static final String CTI_READ = "CTI_READ";

    // queue (modules/service)
    // Keep as literals to avoid core -> service module dependency.
    public static final String QUEUE_READ = "QUEUE_READ";
    // public static final String QUEUE_CREATE = "QUEUE_CREATE";
    public static final String QUEUE_UPDATE = "QUEUE_UPDATE";

    // queue_member (modules/service)
    // 客服工作台 AI 能力（会话小结/意图/情绪/智能质检 POST /api/v1/queue/member/summary 等）依赖
    public static final String QUEUE_MEMBER_READ = "QUEUE_MEMBER_READ";
    public static final String QUEUE_MEMBER_UPDATE = "QUEUE_MEMBER_UPDATE";

    // 
    public static final String ROUTING_POOL_READ = "ROUTING_POOL_READ";
    public static final String ROUTING_POOL_UPDATE = "ROUTING_POOL_UPDATE";

    // workgroup (modules/service)
    // Keep as literals to avoid core -> service module dependency.
    public static final String WORKGROUP_READ = "WORKGROUP_READ";

    // topic_subscription (modules/core)
    public static final String TOPIC_SUBSCRIPTION_READ = "TOPIC_SUBSCRIPTION_READ";

    // kbase (modules/kbase)
    // Keep as literals to avoid core -> kbase module dependency.
    public static final String KBASE_READ = "KBASE_READ";
    public static final String FAQ_READ = "FAQ_READ";
    public static final String QUICK_REPLY_CREATE = "QUICK_REPLY_CREATE";
    public static final String QUICK_REPLY_UPDATE = "QUICK_REPLY_UPDATE";
    public static final String QUICK_REPLY_DELETE = "QUICK_REPLY_DELETE";

    // tag (modules/core)
    public static final String TAG_READ = "TAG_READ";
    public static final String TAG_CREATE = "TAG_CREATE";
    public static final String TAG_UPDATE = "TAG_UPDATE";
    public static final String TAG_DELETE = "TAG_DELETE";
    public static final String TAG_EXPORT = "TAG_EXPORT";

    // disk (modules/disk)
    // Keep as literals to avoid core -> disk module dependency.
    public static final String DISK_READ = "DISK_READ";

    // jobtitle (modules/core) 职务字典
    public static final String JOBTITLE_READ = "JOBTITLE_READ";
    public static final String JOBTITLE_CREATE = "JOBTITLE_CREATE";
    public static final String JOBTITLE_UPDATE = "JOBTITLE_UPDATE";
    public static final String JOBTITLE_DELETE = "JOBTITLE_DELETE";

    // member invitation (modules/core) 成员邀请：ROLE_USER 默认集不包含，ROLE_ADMIN/SUPER 通过全集获得
    public static final String MEMBER_INVITATION_READ = "MEMBER_INVITATION_READ";
    public static final String MEMBER_INVITATION_CREATE = "MEMBER_INVITATION_CREATE";
    public static final String MEMBER_INVITATION_UPDATE = "MEMBER_INVITATION_UPDATE";
    public static final String MEMBER_INVITATION_DELETE = "MEMBER_INVITATION_DELETE";

    // message (modules/core) 普通成员可更新/已读消息
    public static final String MESSAGE_UPDATE = "MESSAGE_UPDATE";
    public static final String MESSAGE_UNREAD_READ = "MESSAGE_UNREAD_READ";

    // topic_subscription (modules/core)
    public static final String TOPIC_SUBSCRIPTION_CREATE = "TOPIC_SUBSCRIPTION_CREATE";
    public static final String TOPIC_SUBSCRIPTION_DELETE = "TOPIC_SUBSCRIPTION_DELETE";

    // upload / url (modules/core)
    public static final String UPLOAD_READ = "UPLOAD_READ";
    public static final String UPLOAD_CREATE = "UPLOAD_CREATE";
    public static final String URL_CREATE = "URL_CREATE";

    // moment / relation (modules/core)
    public static final String MOMENT_READ = "MOMENT_READ";
    public static final String RELATION_READ = "RELATION_READ";

    // group apply / group forum (modules/core)
    public static final String GROUP_MEMBER_APPLY_READ = "GROUP_MEMBER_APPLY_READ";
    public static final String GROUP_MEMBER_APPLY_CREATE = "GROUP_MEMBER_APPLY_CREATE";
    public static final String GROUP_MEMBER_APPLY_UPDATE = "GROUP_MEMBER_APPLY_UPDATE";
    public static final String GROUP_FORUM_READ = "GROUP_FORUM_READ";
    public static final String GROUP_FORUM_CREATE = "GROUP_FORUM_CREATE";
    public static final String GROUP_FORUM_UPDATE = "GROUP_FORUM_UPDATE";
    public static final String GROUP_FORUM_DELETE = "GROUP_FORUM_DELETE";

    // group robot execution (modules/ai)
    public static final String GROUP_ROBOT_EXECUTION_READ = "GROUP_ROBOT_EXECUTION_READ";
    public static final String GROUP_ROBOT_EXECUTION_UPDATE = "GROUP_ROBOT_EXECUTION_UPDATE";

    // llm provider / ollama (modules/ai) 只读：模型列表/配置查询
    public static final String LLM_PROVIDER_READ = "LLM_PROVIDER_READ";
    public static final String OLLAMA4J_READ = "OLLAMA4J_READ";

    // disk (modules/disk) 网盘文件读写，目录级仍由 DiskPermissionEntity ACL 校验
    public static final String DISK_CREATE = "DISK_CREATE";
    public static final String DISK_UPDATE = "DISK_UPDATE";
    public static final String DISK_DELETE = "DISK_DELETE";
    public static final String DISK_FILE_READ = "DISK_FILE_READ";
    public static final String DISK_FILE_CREATE = "DISK_FILE_CREATE";
    public static final String DISK_FILE_UPDATE = "DISK_FILE_UPDATE";
    public static final String DISK_FILE_DELETE = "DISK_FILE_DELETE";
    public static final String DISK_FILE_EXPORT = "DISK_FILE_EXPORT";
    public static final String DISK_STATISTIC_READ = "DISK_STATISTIC_READ";

    // forum post (modules/forum)
    public static final String POST_READ = "POST_READ";
    public static final String POST_CREATE = "POST_CREATE";
    public static final String POST_UPDATE = "POST_UPDATE";

    // kbase translation (modules/kbase)
    public static final String KBASE_TRANSLATION_READ = "KBASE_TRANSLATION_READ";
    public static final String KBASE_TRANSLATION_CREATE = "KBASE_TRANSLATION_CREATE";
    public static final String KBASE_TRANSLATION_UPDATE = "KBASE_TRANSLATION_UPDATE";
    public static final String KBASE_TRANSLATION_DELETE = "KBASE_TRANSLATION_DELETE";

    // webpage / website (modules/kbase) 只读入口
    public static final String WEBPAGE_READ = "WEBPAGE_READ";
    public static final String WEBSITE_READ = "WEBSITE_READ";

    // ticket settings / form / process (modules/ticket)
    public static final String TICKET_SETTINGS_READ = "TICKET_SETTINGS_READ";
    public static final String TICKET_SETTINGS_UPDATE = "TICKET_SETTINGS_UPDATE";
    public static final String TICKET_FORM_READ = "TICKET_FORM_READ";
    public static final String TICKET_FORM_CREATE = "TICKET_FORM_CREATE";
    public static final String TICKET_FORM_UPDATE = "TICKET_FORM_UPDATE";
    public static final String THREAD_PROCESS_READ = "THREAD_PROCESS_READ";
    public static final String PROCESS_READ = "PROCESS_READ";
    public static final String PROCESS_CREATE = "PROCESS_CREATE";
    public static final String PROCESS_UPDATE = "PROCESS_UPDATE";
    public static final String WORKFLOW_READ = "WORKFLOW_READ";

    // remote (modules/remote) 远程协助
    public static final String REMOTE_READ = "REMOTE_READ";
    public static final String REMOTE_CREATE = "REMOTE_CREATE";
    public static final String REMOTE_UPDATE = "REMOTE_UPDATE";

    // voc (modules/voc)
    public static final String FEEDBACK_READ = "FEEDBACK_READ";
    public static final String VOC_COMMENT_READ = "VOC_COMMENT_READ";

    // organization apply (modules/core)
    public static final String ORGANIZATION_APPLY_CREATE = "ORGANIZATION_APPLY_CREATE";
    public static final String ORGANIZATION_APPLY_UPDATE = "ORGANIZATION_APPLY_UPDATE";

    // customer (modules/crm) 只读
    public static final String CUSTOMER_READ = "CUSTOMER_READ";

    // call customer / call customer list (enterprise/call) 联系人/客户名单
    // Keep as literals to avoid core -> enterprise/call module dependency.
    public static final String CALL_CUSTOMER_LIST_READ = "CALL_CUSTOMER_LIST_READ";
    public static final String CALL_CUSTOMER_LIST_CREATE = "CALL_CUSTOMER_LIST_CREATE";
    public static final String CALL_CUSTOMER_LIST_UPDATE = "CALL_CUSTOMER_LIST_UPDATE";
    public static final String CALL_CUSTOMER_LIST_DELETE = "CALL_CUSTOMER_LIST_DELETE";
    public static final String CALL_CUSTOMER_READ = "CALL_CUSTOMER_READ";
    public static final String CALL_CUSTOMER_CREATE = "CALL_CUSTOMER_CREATE";
    public static final String CALL_CUSTOMER_UPDATE = "CALL_CUSTOMER_UPDATE";
    public static final String CALL_CUSTOMER_DELETE = "CALL_CUSTOMER_DELETE";

    // cdr (enterprise/call) 话单：call 前端通话记录列表/详情（/api/v1/cdr/query/org）
    // 与转写（POST /api/v1/cdr/transcribe）依赖
    // Keep as literals to avoid core -> enterprise/call module dependency.
    public static final String CDR_READ = "CDR_READ";
    public static final String CDR_CREATE = "CDR_CREATE";
    public static final String CDR_UPDATE = "CDR_UPDATE";
    public static final String CDR_DELETE = "CDR_DELETE";

    // call settings (modules/call) 坐席分机配置：签入/签出（POST /api/v1/call/settings/update/signed-in）
    // 与 /query/agent 读取依赖。仅 READ/UPDATE，CREATE/DELETE/EXPORT 属管理端配置。
    public static final String CALL_SETTINGS_READ = "CALL_SETTINGS_READ";
    public static final String CALL_SETTINGS_UPDATE = "CALL_SETTINGS_UPDATE";

    // acd agent state (enterprise/call) 坐席状态：SoftphoneToolbar 查询状态/结束话后处理
    // （/api/v1/acd/agent_state/query/org、/wrapup/finish）依赖。仅 READ/UPDATE。
    public static final String ACD_AGENT_STATE_READ = "ACD_AGENT_STATE_READ";
    public static final String ACD_AGENT_STATE_UPDATE = "ACD_AGENT_STATE_UPDATE";

    // call popup (enterprise/call) 来电弹屏：/api/v1/call_popup/query/current/enabled 依赖。仅 READ。
    public static final String CALL_POPUP_READ = "CALL_POPUP_READ";


    // visitor (modules/service)
    public static final String VISITOR_READ = "VISITOR_READ";
    public static final String VISITOR_CREATE = "VISITOR_CREATE";
    public static final String VISITOR_UPDATE = "VISITOR_UPDATE";
    public static final String VISITOR_DELETE = "VISITOR_DELETE";
    public static final String VISITOR_EXPORT = "VISITOR_EXPORT";

    // browse 
    public static final String BROWSE_READ = "BROWSE_READ";
    public static final String BROWSE_CREATE = "BROWSE_CREATE";
    public static final String BROWSE_UPDATE = "BROWSE_UPDATE";
    public static final String BROWSE_DELETE = "BROWSE_DELETE"; 
    public static final String BROWSE_EXPORT = "BROWSE_EXPORT";

    // shop
    public static final String SHOP_READ = "SHOP_READ";
    public static final String SHOP_CREATE = "SHOP_CREATE";
    public static final String SHOP_UPDATE = "SHOP_UPDATE";
    public static final String SHOP_DELETE = "SHOP_DELETE";
    public static final String SHOP_EXPORT = "SHOP_EXPORT";

    // order
    public static final String ORDER_READ = "ORDER_READ";
    public static final String ORDER_CREATE = "ORDER_CREATE";
    public static final String ORDER_UPDATE = "ORDER_UPDATE";
    public static final String ORDER_DELETE = "ORDER_DELETE";
    public static final String ORDER_EXPORT = "ORDER_EXPORT";

    // goods
    public static final String GOODS_READ = "GOODS_READ";
    public static final String GOODS_CREATE = "GOODS_CREATE";
    public static final String GOODS_UPDATE = "GOODS_UPDATE";
    public static final String GOODS_DELETE = "GOODS_DELETE";
    public static final String GOODS_EXPORT = "GOODS_EXPORT";

    // robot
    public static final String ROBOT_READ = "ROBOT_READ";
    public static final String ROBOT_CREATE = "ROBOT_CREATE";
    public static final String ROBOT_UPDATE = "ROBOT_UPDATE";
    public static final String ROBOT_DELETE = "ROBOT_DELETE";
    public static final String ROBOT_EXPORT = "ROBOT_EXPORT";

    // ticket comment (modules/ticket)
    public static final String TICKET_COMMENT_READ = "TICKET_COMMENT_READ";
    public static final String TICKET_COMMENT_CREATE = "TICKET_COMMENT_CREATE";
    public static final String TICKET_COMMENT_UPDATE = "TICKET_COMMENT_UPDATE";
    public static final String TICKET_COMMENT_DELETE = "TICKET_COMMENT_DELETE";
    // public static final String TICKET_COMMENT_EXPORT = "TICKET_COMMENT_EXPORT";

    public static final Set<String> DEFAULT_ROLE_USER_AUTHORITY_VALUES = Set.of(
            USER_READ,
            USER_UPDATE,
            // connection 在线状态查询（桌面端 presence 接口）
            CONNECTION_READ,
            // black 黑名单增删改查（普通成员可管理黑名单）
            BLACK_READ,
            BLACK_CREATE,
            BLACK_UPDATE,
            BLACK_DELETE,
            //
            MESSAGE_READ,
            MESSAGE_CREATE,
            //
            THREAD_READ,
            THREAD_CREATE,
            THREAD_UPDATE,

            // calendar
            CALENDAR_READ,
            CALENDAR_CREATE,
            CALENDAR_UPDATE,
            CALENDAR_DELETE,
            CALENDAR_EXPORT,

            // task
            TASK_READ,
            TASK_CREATE,
            TASK_UPDATE,
            TASK_DELETE,
            TASK_EXPORT,

            // task list
            TASK_LIST_READ,
            TASK_LIST_CREATE,
            TASK_LIST_UPDATE,
            TASK_LIST_DELETE,
            TASK_LIST_EXPORT,

            // task comment
            TASK_COMMENT_READ,
            TASK_COMMENT_CREATE,
            TASK_COMMENT_UPDATE,
            TASK_COMMENT_DELETE,
            TASK_COMMENT_EXPORT,
            
            // ticket category
            CATEGORY_READ,
            CATEGORY_CREATE,
            CATEGORY_UPDATE,
            CATEGORY_DELETE,
            //
            TICKET_READ,
            TICKET_CREATE,
            TICKET_UPDATE,
            TICKET_DELETE,
            //
            ORGANIZATION_CREATE,
            ORGANIZATION_READ,
            ORGANIZATION_UPDATE,
            TOPIC_SUBSCRIPTION_READ,
            // 
            DEPARTMENT_READ,
            //
            MEMBER_READ,
            MEMBER_UPDATE,
            //
            GROUP_READ,
            GROUP_CREATE,
            GROUP_UPDATE,
            GROUP_DELETE,
            //
            AGENT_SEAT_READ,
            // 
            ROOM_READ,
            ROOM_CREATE,
            ROOM_UPDATE,
            ROOM_DELETE,
            // 
            NOTIFICATION_READ,
            NOTIFICATION_CREATE,
            NOTIFICATION_UPDATE,
            NOTIFICATION_DELETE,
            NOTIFICATION_EXPORT,

            // 
            TAG_CREATE,
            TAG_READ,
            TAG_UPDATE,
            TAG_DELETE,

            // disk 网盘入口权限：目录级操作由 DiskPermissionEntity ACL 逐资源校验
            DISK_READ,

            // jobtitle 职务字典：普通成员仅读（MemberDrawer 候选项）
            JOBTITLE_READ,

            // robot
            ROBOT_READ,
            ROBOT_CREATE,
            ROBOT_UPDATE,
            ROBOT_DELETE,

            // ticket comment
            TICKET_COMMENT_READ,
            TICKET_COMMENT_CREATE,
            TICKET_COMMENT_UPDATE,
            TICKET_COMMENT_DELETE,

            // message update / unread
            MESSAGE_UPDATE,
            MESSAGE_UNREAD_READ,

            // topic subscription
            TOPIC_SUBSCRIPTION_CREATE,
            TOPIC_SUBSCRIPTION_DELETE,

            // upload / url
            UPLOAD_READ,
            UPLOAD_CREATE,
            URL_CREATE,

            // moment / relation
            MOMENT_READ,
            RELATION_READ,

            // group apply / group forum
            GROUP_MEMBER_APPLY_READ,
            GROUP_MEMBER_APPLY_CREATE,
            GROUP_MEMBER_APPLY_UPDATE,
            GROUP_FORUM_READ,
            GROUP_FORUM_CREATE,
            GROUP_FORUM_UPDATE,
            GROUP_FORUM_DELETE,

            // group robot execution
            GROUP_ROBOT_EXECUTION_READ,
            GROUP_ROBOT_EXECUTION_UPDATE,

            // llm provider / ollama 只读
            LLM_PROVIDER_READ,
            OLLAMA4J_READ,

            // disk 网盘：入口+文件级读写，目录级仍由 ACL 校验
            DISK_CREATE,
            DISK_UPDATE,
            DISK_DELETE,
            DISK_FILE_READ,
            DISK_FILE_CREATE,
            DISK_FILE_UPDATE,
            DISK_FILE_DELETE,
            DISK_FILE_EXPORT,
            DISK_STATISTIC_READ,

            // forum post
            POST_READ,
            POST_CREATE,
            POST_UPDATE,

            // kbase translation
            KBASE_TRANSLATION_READ,
            KBASE_TRANSLATION_CREATE,
            KBASE_TRANSLATION_UPDATE,
            KBASE_TRANSLATION_DELETE,

            // webpage / website 只读
            WEBPAGE_READ,
            WEBSITE_READ,

            // ticket settings / form / process 只读+表单提交
            TICKET_SETTINGS_READ,
            TICKET_SETTINGS_UPDATE,
            TICKET_FORM_READ,
            TICKET_FORM_CREATE,
            TICKET_FORM_UPDATE,
            THREAD_PROCESS_READ,
            PROCESS_READ,
            PROCESS_CREATE,
            PROCESS_UPDATE,
            WORKFLOW_READ,

            // remote 远程协助
            REMOTE_READ,
            REMOTE_CREATE,
            REMOTE_UPDATE,

            // voc
            FEEDBACK_READ,
            VOC_COMMENT_READ,

            // organization apply
            ORGANIZATION_APPLY_CREATE,
            ORGANIZATION_APPLY_UPDATE,

            // customer 只读
            CUSTOMER_READ,

            // call 联系人/客户名单：call 前端「联系人」菜单（/api/v1/call/customer_list/query/org、
            // /api/v1/call/customer/query/org）依赖，普通成员点击即呼需可读写
            CALL_CUSTOMER_LIST_READ,
            CALL_CUSTOMER_LIST_CREATE,
            CALL_CUSTOMER_LIST_UPDATE,
            CALL_CUSTOMER_LIST_DELETE,
            CALL_CUSTOMER_READ,
            CALL_CUSTOMER_CREATE,
            CALL_CUSTOMER_UPDATE,
            CALL_CUSTOMER_DELETE,

            // cdr 话单：call 前端「通话记录」列表与转写按钮依赖，普通成员可查看/管理自己的话单
            CDR_READ,
            CDR_CREATE,
            CDR_UPDATE,
            CDR_DELETE,

            // call settings 签入/签出：call 前端 SIP 工具栏 signIn/signOut 依赖，普通成员可操作自己的分机
            CALL_SETTINGS_READ,
            CALL_SETTINGS_UPDATE,

            // acd 坐席状态：SIP 工具栏查询状态/结束话后处理依赖
            ACD_AGENT_STATE_READ,
            ACD_AGENT_STATE_UPDATE,

            // call popup 来电弹屏：普通成员接听来电时弹出客户信息依赖
            CALL_POPUP_READ
    );

    /**
     * ROLE_AGENT: 额外默认权限（非知识库 read 前缀匹配范围内的权限）
     */
    public static final Set<String> DEFAULT_ROLE_AGENT_EXTRA_AUTHORITY_VALUES = Set.of(
            MESSAGE_LEAVE_READ,
            MESSAGE_LEAVE_UPDATE,
            MESSAGE_RATING_READ,
            MESSAGE_RATING_UPDATE,
            // 
            AGENT_READ,
            AGENT_UPDATE,
            AGENT_SEAT_READ,
            AGENT_STATUS_READ,
            AGENT_STATUS_CREATE,
            AGENT_SETTINGS_READ,
            AGENT_SETTINGS_UPDATE,
            // 
            CTI_READ,
            QUEUE_READ,
            // 会话小结等 AI 接口（/api/v1/queue/member/summary）需要 QUEUE_MEMBER_UPDATE，客服默认具备
            QUEUE_MEMBER_READ,
            QUEUE_MEMBER_UPDATE,
            WORKGROUP_READ,
            ROUTING_POOL_READ,
            ROUTING_POOL_UPDATE,

            // 快捷回复：ROLE_AGENT 默认需要增删改
            QUICK_REPLY_CREATE,
            QUICK_REPLY_UPDATE,
            QUICK_REPLY_DELETE,

            // 
            VISITOR_READ,
            VISITOR_CREATE,
            VISITOR_UPDATE,
            VISITOR_DELETE,
            VISITOR_EXPORT,

            // 
            BROWSE_READ,
            BROWSE_CREATE,
            BROWSE_UPDATE,
            BROWSE_DELETE,
            BROWSE_EXPORT,

            // shop
            SHOP_READ,
            SHOP_CREATE,
            SHOP_UPDATE,
            SHOP_DELETE,
            SHOP_EXPORT,

            // order
            ORDER_READ,
            ORDER_CREATE,
            ORDER_UPDATE,
            ORDER_DELETE,   
            ORDER_EXPORT,

            // goods
            GOODS_READ,
            GOODS_CREATE,
            GOODS_UPDATE,
            GOODS_DELETE,
            GOODS_EXPORT,

            QUEUE_UPDATE
        );

    public static boolean isKbaseReadPermission(String permissionValue) {
        if (!StringUtils.hasText(permissionValue)) {
            return false;
        }
        if (!permissionValue.endsWith("_READ")) {
            return false;
        }
        return KBASE_READ_PREFIXES.stream().anyMatch(permissionValue::startsWith);
    }

    /**
     * ROLE_ADMIN 默认不获得的权限：Settings 写入/更新（CREATE/UPDATE/DELETE）+ 登录审计日志。
     * 登录/改密审计日志仅超级管理员可见（与 LoginLogRestController 的 superUser 强校验口径一致），
     * 需在 RoleInitializer / RoleEventListener / RoleRestService 三处保持同一口径，故集中在此判定。
     */
    public static boolean isAdminExcludedPermission(String permissionValue) {
        return SETTINGS_CREATE.equals(permissionValue) || SETTINGS_UPDATE.equals(permissionValue)
                || SETTINGS_DELETE.equals(permissionValue)
                || LOGIN_LOG_READ.equals(permissionValue) || LOGIN_LOG_EXPORT.equals(permissionValue);
    }
}
