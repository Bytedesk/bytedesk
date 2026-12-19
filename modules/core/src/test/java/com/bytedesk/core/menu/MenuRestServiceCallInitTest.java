package com.bytedesk.core.menu;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;

class MenuRestServiceCallInitTest {

    @Test
    void initializationKeepsCallMenuSettingsAndLinksChildrenToTheirOwnParents() {
        MenuRepository repository = mock(MenuRepository.class);
        Map<String, MenuEntity> entries = new HashMap<>();
        addExisting(entries, MenuTypeEnum.ADMIN, MenuInitData.adminMenus());
        addExisting(entries, MenuTypeEnum.DESKTOP, MenuInitData.desktopMenus());
        addExisting(entries, MenuTypeEnum.CALL_ADMIN, MenuInitData.callAdminMenus());
        addExisting(entries, MenuTypeEnum.CALL, MenuInitData.callMenus());

        MenuEntity call = entries.get("CALL:/callcenter");
        call.setEnabled(false);
        call.setVipLevel(3);
        when(repository.findByLinkAndOrgUidIsNullAndType(anyString(), anyString()))
                .thenAnswer(invocation -> Optional.ofNullable(entries.get(
                        invocation.getArgument(1) + ":" + invocation.getArgument(0))));
        when(repository.save(any(MenuEntity.class))).thenAnswer(invocation -> invocation.getArgument(0));

        new MenuRestService(repository, null, null, null, null).initMenus();

        assertThat(call.getEnabled()).isFalse();
        assertThat(call.getVipLevel()).isEqualTo(3);
        assertThat(entries.get("CALL_ADMIN:/super/menu").getParentUid())
                .isEqualTo(entries.get("CALL_ADMIN:/super").getUid());
        assertThat(entries.get("CALL_ADMIN:/call/cdr").getParentUid())
                .isEqualTo(entries.get("CALL_ADMIN:/call").getUid());
        assertThat(entries.get("ADMIN:/call/cdr").getParentUid())
                .isEqualTo(entries.get("ADMIN:/call").getUid());
    }

    private static void addExisting(Map<String, MenuEntity> entries, MenuTypeEnum type,
            List<MenuInitData.MenuSeed> seeds) {
        for (MenuInitData.MenuSeed seed : seeds) {
            MenuEntity entity = new MenuEntity();
            entity.setUid(type.name() + ":" + seed.getKey());
            entity.setEnabled(true);
            entries.put(type.name() + ":" + seed.getLink(), entity);
        }
    }
}
