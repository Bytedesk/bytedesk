package com.bytedesk.ticket.ticket;

import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.bytedesk.core.enums.ChannelEnum;
import com.bytedesk.core.member.MemberRepository;
import com.bytedesk.core.rbac.auth.AuthService;
import com.bytedesk.core.rbac.user.UserDetailsImpl;
import com.bytedesk.core.rbac.user.UserEntity;
import com.bytedesk.core.utils.JsonResult;

import lombok.AllArgsConstructor;

@RestController
@RequestMapping("/api/v1/ticket/dsh/query")
@AllArgsConstructor
public class TicketDshRestController {

    private final TicketRestService ticketRestService;
    private final AuthService authService;
    private final MemberRepository memberRepository;

    @PreAuthorize(TicketPermissions.HAS_TICKET_READ)
    @GetMapping("/uid")
    public ResponseEntity<?> queryByUid(@RequestParam String orgUid, @RequestParam String uid) {
        requireMember(orgUid);
        if (!StringUtils.hasText(uid)) {
            throw new IllegalArgumentException("Ticket uid is required");
        }
        TicketRequest request = new TicketRequest();
        request.setOrgUid(orgUid);
        request.setUid(uid);
        return ResponseEntity.ok(JsonResult.success(ticketRestService.queryByUid(request)));
    }

    @PreAuthorize(TicketPermissions.HAS_TICKET_READ)
    @GetMapping({ "/org", "/user" })
    public ResponseEntity<?> query(
            @RequestParam String orgUid,
            @RequestParam(required = false) String userUid,
            @RequestParam(required = false) String searchText,
            @RequestParam(required = false) String ticketNumber,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String priority,
            @RequestParam(required = false) String type,
            @RequestParam(defaultValue = "0") int pageNumber,
            @RequestParam(defaultValue = "10") int pageSize) {
        requireMember(orgUid);
        if (pageNumber < 0 || pageSize < 1 || pageSize > 50) {
            throw new IllegalArgumentException("Invalid pagination");
        }
        TicketRequest request = new TicketRequest();
        request.setOrgUid(orgUid);
        request.setUserUid(userUid);
        request.setSearchText(searchText);
        request.setTicketNumber(ticketNumber);
        request.setStatus(status);
        request.setPriority(priority);
        request.setType(type);
        request.setPageNumber(pageNumber);
        request.setPageSize(pageSize);
        return ResponseEntity.ok(JsonResult.success(ticketRestService.queryByOrgForWorkbench(request)));
    }

    private void requireMember(String orgUid) {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        UserEntity user = authService.getUser();
        if (!StringUtils.hasText(orgUid) || authentication == null || !authentication.isAuthenticated()
                || !(authentication.getPrincipal() instanceof UserDetailsImpl principal)
                || ChannelEnum.WEB_VISITOR.name().equalsIgnoreCase(principal.getChannel())
                || !orgUid.equals(principal.getOrgUid())
                || user == null || !StringUtils.hasText(user.getUid())
                || !user.getUid().equals(principal.getUid())
                || memberRepository.findByUser_UidAndOrgUidAndDeletedFalse(user.getUid(), orgUid).isEmpty()) {
            throw new AccessDeniedException("Organization access denied");
        }
    }
}
