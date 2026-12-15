// package com.bytedesk.core.member;
// 
// import org.springframework.ai.tool.annotation.Tool;
// import org.springframework.ai.tool.annotation.ToolParam;
// import org.springframework.stereotype.Component;
// 
// import com.bytedesk.core.base.BaseTools;
// import com.fasterxml.jackson.databind.ObjectMapper;
// 
// @Component
// public class MemberTools extends BaseTools<MemberRequest, MemberResponse> {
// 
//     public MemberTools(MemberRestService restService, ObjectMapper objectMapper) {
//         super("member", MemberRequest.class, restService, objectMapper);
//     }
// 
//     @Tool(name = "member_query_by_uid", description = "Query member by uid. This tool returns structured data for AI tool invocation.")
//     public Object memberQueryByUid(
//             @ToolParam(description = "uid") String uid,
//             @ToolParam(description = "orgUid", required = false) String orgUid) {
//         return doQueryByUid(uid, orgUid);
//     }
// 
//     @Tool(name = "member_query_by_org", description = "Query member by org with request json. This tool returns structured data for AI tool invocation.")
//     public Object memberQueryByOrg(@ToolParam(description = "MemberRequest json") String requestJson) {
//         return doQueryByOrg(requestJson);
//     }
// 
//     @Tool(name = "member_query_by_user", description = "Query member by user with request json. This tool returns structured data for AI tool invocation.")
//     public Object memberQueryByUser(@ToolParam(description = "MemberRequest json") String requestJson) {
//         return doQueryByUser(requestJson);
//     }
// 
//     @Tool(name = "member_create", description = "Create member with request json. This tool returns structured data for AI tool invocation.")
//     public Object memberCreate(@ToolParam(description = "MemberRequest json") String requestJson) {
//         return doCreate(requestJson);
//     }
// 
//     @Tool(name = "member_update", description = "Update member with request json. This tool returns structured data for AI tool invocation.")
//     public Object memberUpdate(@ToolParam(description = "MemberRequest json") String requestJson) {
//         return doUpdate(requestJson);
//     }
// 
//     @Tool(name = "member_delete_by_uid", description = "Delete member by uid. This tool returns structured data for AI tool invocation.")
//     public Object memberDeleteByUid(@ToolParam(description = "uid") String uid) {
//         return doDeleteByUid(uid);
//     }
// }
