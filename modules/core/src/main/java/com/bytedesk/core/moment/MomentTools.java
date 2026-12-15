// package com.bytedesk.core.moment;
// 
// import org.springframework.ai.tool.annotation.Tool;
// import org.springframework.ai.tool.annotation.ToolParam;
// import org.springframework.stereotype.Component;
// 
// import com.bytedesk.core.base.BaseTools;
// import com.fasterxml.jackson.databind.ObjectMapper;
// 
// @Component
// public class MomentTools extends BaseTools<MomentRequest, MomentResponse> {
// 
//     public MomentTools(MomentRestService restService, ObjectMapper objectMapper) {
//         super("moment", MomentRequest.class, restService, objectMapper);
//     }
// 
//     @Tool(name = "moment_query_by_uid", description = "Query moment by uid. This tool returns structured data for AI tool invocation.")
//     public Object momentQueryByUid(
//             @ToolParam(description = "uid") String uid,
//             @ToolParam(description = "orgUid", required = false) String orgUid) {
//         return doQueryByUid(uid, orgUid);
//     }
// 
//     @Tool(name = "moment_query_by_org", description = "Query moment by org with request json. This tool returns structured data for AI tool invocation.")
//     public Object momentQueryByOrg(@ToolParam(description = "MomentRequest json") String requestJson) {
//         return doQueryByOrg(requestJson);
//     }
// 
//     @Tool(name = "moment_query_by_user", description = "Query moment by user with request json. This tool returns structured data for AI tool invocation.")
//     public Object momentQueryByUser(@ToolParam(description = "MomentRequest json") String requestJson) {
//         return doQueryByUser(requestJson);
//     }
// 
//     @Tool(name = "moment_create", description = "Create moment with request json. This tool returns structured data for AI tool invocation.")
//     public Object momentCreate(@ToolParam(description = "MomentRequest json") String requestJson) {
//         return doCreate(requestJson);
//     }
// 
//     @Tool(name = "moment_update", description = "Update moment with request json. This tool returns structured data for AI tool invocation.")
//     public Object momentUpdate(@ToolParam(description = "MomentRequest json") String requestJson) {
//         return doUpdate(requestJson);
//     }
// 
//     @Tool(name = "moment_delete_by_uid", description = "Delete moment by uid. This tool returns structured data for AI tool invocation.")
//     public Object momentDeleteByUid(@ToolParam(description = "uid") String uid) {
//         return doDeleteByUid(uid);
//     }
// }
