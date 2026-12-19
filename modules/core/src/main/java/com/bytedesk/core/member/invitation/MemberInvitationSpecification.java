package com.bytedesk.core.member.invitation;

import java.util.ArrayList;
import java.util.List;

import org.springframework.data.jpa.domain.Specification;
import org.springframework.util.StringUtils;

import com.bytedesk.core.base.BaseSpecification;
import com.bytedesk.core.rbac.auth.AuthService;

import jakarta.persistence.criteria.Predicate;

public class MemberInvitationSpecification
        extends BaseSpecification<MemberInvitationEntity, MemberInvitationRequest> {

    public static Specification<MemberInvitationEntity> search(MemberInvitationRequest request,
            AuthService authService) {
        return (root, query, criteriaBuilder) -> {
            List<Predicate> predicates = new ArrayList<>(getBasicPredicates(root, criteriaBuilder, request, authService));

            if (StringUtils.hasText(request.getInviteType())) {
                predicates.add(criteriaBuilder.equal(root.get("inviteType"), request.getInviteType().toUpperCase()));
            }
            if (StringUtils.hasText(request.getStatus())) {
                predicates.add(criteriaBuilder.equal(root.get("status"), request.getStatus().toUpperCase()));
            }
            if (StringUtils.hasText(request.getSearchText())) {
                String keyword = "%" + request.getSearchText().trim().toLowerCase() + "%";
                predicates.add(criteriaBuilder.like(criteriaBuilder.lower(root.get("email")), keyword));
            }
            return criteriaBuilder.and(predicates.toArray(new Predicate[0]));
        };
    }

}
