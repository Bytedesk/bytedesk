// package com.bytedesk.core.thread;
// 
// import org.springframework.ai.tool.annotation.Tool;
// import org.springframework.ai.tool.annotation.ToolParam;
// import org.springframework.stereotype.Component;
// 
// import com.bytedesk.core.base.BaseTools;
// import com.fasterxml.jackson.databind.ObjectMapper;
// 
// @Component
// public class ThreadTools extends BaseTools<ThreadRequest, ThreadResponse> {
// 
//     public ThreadTools(ThreadRestService restService, ObjectMapper objectMapper) {
//         super("thread", ThreadRequest.class, restService, objectMapper);
//     }
// 
//     @Tool(name = "thread_query_by_uid", description = "Query thread by uid. This tool returns structured data for AI tool invocation.")
//     public Object threadQueryByUid(
//             @ToolParam(description = "uid") String uid,
//             @ToolParam(description = "orgUid", required = false) String orgUid) {
//         return doQueryByUid(uid, orgUid);
//     }
// 
//     @Tool(name = "thread_query_by_org", description = "Query thread by org with request json. This tool returns structured data for AI tool invocation.")
//     public Object threadQueryByOrg(@ToolParam(description = "ThreadRequest json") String requestJson) {
//         return doQueryByOrg(requestJson);
//     }
// 
//     @Tool(name = "thread_query_by_user", description = "Query thread by user with request json. This tool returns structured data for AI tool invocation.")
//     public Object threadQueryByUser(@ToolParam(description = "ThreadRequest json") String requestJson) {
//         return doQueryByUser(requestJson);
//     }
// 
//     @Tool(name = "thread_create", description = "Create thread with request json. This tool returns structured data for AI tool invocation.")
//     public Object threadCreate(@ToolParam(description = "ThreadRequest json") String requestJson) {
//         return doCreate(requestJson);
//     }
// 
//     @Tool(name = "thread_update", description = "Update thread with request json. This tool returns structured data for AI tool invocation.")
//     public Object threadUpdate(@ToolParam(description = "ThreadRequest json") String requestJson) {
//         return doUpdate(requestJson);
//     }
// 
//     @Tool(name = "thread_delete_by_uid", description = "Delete thread by uid. This tool returns structured data for AI tool invocation.")
//     public Object threadDeleteByUid(@ToolParam(description = "uid") String uid) {
//         return doDeleteByUid(uid);
//     }
// }
