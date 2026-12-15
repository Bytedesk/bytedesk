// package com.bytedesk.core.action;
// 
// import org.springframework.ai.tool.annotation.Tool;
// import org.springframework.ai.tool.annotation.ToolParam;
// import org.springframework.stereotype.Component;
// 
// import com.bytedesk.core.base.BaseTools;
// import com.fasterxml.jackson.databind.ObjectMapper;
// 
// @Component
// public class ActionTools extends BaseTools<ActionRequest, ActionResponse> {
// 
//     public ActionTools(ActionRestService restService, ObjectMapper objectMapper) {
//         super("action", ActionRequest.class, restService, objectMapper);
//     }
// 
//     @Tool(name = "action_query_by_uid", description = "Query action by uid. This tool returns structured data for AI tool invocation.")
//     public Object actionQueryByUid(
//             @ToolParam(description = "uid") String uid,
//             @ToolParam(description = "orgUid", required = false) String orgUid) {
//         return doQueryByUid(uid, orgUid);
//     }
// 
//     @Tool(name = "action_query_by_org", description = "Query action by org with request json. This tool returns structured data for AI tool invocation.")
//     public Object actionQueryByOrg(@ToolParam(description = "ActionRequest json") String requestJson) {
//         return doQueryByOrg(requestJson);
//     }
// 
//     @Tool(name = "action_query_by_user", description = "Query action by user with request json. This tool returns structured data for AI tool invocation.")
//     public Object actionQueryByUser(@ToolParam(description = "ActionRequest json") String requestJson) {
//         return doQueryByUser(requestJson);
//     }
// 
//     @Tool(name = "action_create", description = "Create action with request json. This tool returns structured data for AI tool invocation.")
//     public Object actionCreate(@ToolParam(description = "ActionRequest json") String requestJson) {
//         return doCreate(requestJson);
//     }
// 
//     @Tool(name = "action_update", description = "Update action with request json. This tool returns structured data for AI tool invocation.")
//     public Object actionUpdate(@ToolParam(description = "ActionRequest json") String requestJson) {
//         return doUpdate(requestJson);
//     }
// 
//     @Tool(name = "action_delete_by_uid", description = "Delete action by uid. This tool returns structured data for AI tool invocation.")
//     public Object actionDeleteByUid(@ToolParam(description = "uid") String uid) {
//         return doDeleteByUid(uid);
//     }
// }
