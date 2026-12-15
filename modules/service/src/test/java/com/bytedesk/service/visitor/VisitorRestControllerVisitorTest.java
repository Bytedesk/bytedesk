package com.bytedesk.service.visitor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.Optional;
import java.util.concurrent.ExecutorService;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;

import com.bytedesk.ai.robot.RobotEntity;
import com.bytedesk.ai.robot.RobotRepository;
import com.bytedesk.ai.robot.RobotService;
import com.bytedesk.ai.robot_settings.RobotSettingsEntity;
import com.bytedesk.ai.robot_settings.RobotSettingsRepository;
import com.bytedesk.core.message.IMessageSendService;
import com.bytedesk.core.message.MessageRequest;
import com.bytedesk.core.message.MessageRestService;
import com.bytedesk.core.constant.TypeConsts;
import com.bytedesk.core.message_unread.MessageUnreadRestService;
import com.bytedesk.core.thread.ThreadRestService;
import com.bytedesk.core.utils.JsonResult;
import com.bytedesk.kbase.auto_reply.AutoReplyService;
import com.bytedesk.kbase.settings_service.ServiceSettingsEntity;
import com.bytedesk.kbase.taboo.TabooService;
import com.bytedesk.service.agent.AgentEntity;
import com.bytedesk.service.agent.AgentPublicResponse;
import com.bytedesk.service.agent.AgentRepository;
import com.bytedesk.service.agent.AgentRestService;
import com.bytedesk.service.agent_settings.AgentSettingsEntity;
import com.bytedesk.service.agent_settings.AgentSettingsRepository;
import com.bytedesk.service.workgroup.WorkgroupEntity;
import com.bytedesk.service.workgroup.WorkgroupRepository;
import com.bytedesk.service.workgroup_settings.WorkgroupSettingsEntity;
import com.bytedesk.service.workgroup_settings.WorkgroupSettingsRepository;
import com.bytedesk.core.ip.IpService;

class VisitorRestControllerVisitorTest {

    private MessageRestService messageRestService;
    private VisitorRestService visitorRestService;
    private AgentRestService agentRestService;
    private AgentRepository agentRepository;
    private WorkgroupRepository workgroupRepository;
    private RobotRepository robotRepository;
    private RobotSettingsRepository robotSettingsRepository;
    private VisitorRestControllerVisitor controller;

    @BeforeEach
    void setUp() {
        messageRestService = mock(MessageRestService.class);
        visitorRestService = mock(VisitorRestService.class);
        agentRestService = mock(AgentRestService.class);
        agentRepository = mock(AgentRepository.class);
        workgroupRepository = mock(WorkgroupRepository.class);
        robotRepository = mock(RobotRepository.class);
        robotSettingsRepository = mock(RobotSettingsRepository.class);
        controller = new VisitorRestControllerVisitor(
                visitorRestService,
                mock(MessageUnreadRestService.class),
                mock(IMessageSendService.class),
                messageRestService,
                mock(ThreadRestService.class),
                mock(IpService.class),
                mock(RobotService.class),
                agentRestService,
                mock(TabooService.class),
                mock(AutoReplyService.class),
                agentRepository,
                workgroupRepository,
                robotRepository,
                mock(AgentSettingsRepository.class),
                mock(WorkgroupSettingsRepository.class),
                robotSettingsRepository,
                mock(ExecutorService.class));
    }

    @Test
    void embedSettingsSelectsAgentAndWorkgroupServiceSettings() {
        ServiceSettingsEntity service = ServiceSettingsEntity.builder()
                .embedDomainWhitelistEnabled(true)
                .embedDomainWhitelist("example.com")
                .build();
        AgentEntity agent = mock(AgentEntity.class);
        when(agent.getSettings()).thenReturn(AgentSettingsEntity.builder().serviceSettings(service).build());
        when(agentRepository.findByUid("agent")).thenReturn(Optional.of(agent));
        WorkgroupEntity group = mock(WorkgroupEntity.class);
        when(group.getSettings()).thenReturn(WorkgroupSettingsEntity.builder().serviceSettings(service).build());
        when(workgroupRepository.findByUid("group")).thenReturn(Optional.of(group));

        var expected = new VisitorRestControllerVisitor.EmbedSettings(true, "example.com");
        assertThat(controller.embedSettings("0", "agent", false, false, null)).isEqualTo(expected);
        assertThat(controller.embedSettings("1", "group", false, false, null)).isEqualTo(expected);
    }

    @Test
    void embedSettingsSelectsPublishedDraftAndDebugPreviewForRobot() {
        ServiceSettingsEntity published = ServiceSettingsEntity.builder()
                .embedDomainWhitelistEnabled(true)
                .embedDomainWhitelist("example.com")
                .build();
        ServiceSettingsEntity draft = ServiceSettingsEntity.builder()
                .embedDomainWhitelistEnabled(true)
                .embedDomainWhitelist("*.example.com")
                .build();
        RobotEntity robot = mock(RobotEntity.class);
        when(robot.getSettings()).thenReturn(RobotSettingsEntity.builder()
                .serviceSettings(published).draftServiceSettings(draft).build());
        when(robotRepository.findByUid("robot")).thenReturn(Optional.of(robot));

        assertThat(controller.embedSettings("2", "robot", false, false, null))
                .isEqualTo(new VisitorRestControllerVisitor.EmbedSettings(true, "example.com"));
        assertThat(controller.embedSettings("ROBOT", "robot", false, true, null))
                .isEqualTo(new VisitorRestControllerVisitor.EmbedSettings(true, "*.example.com"));

        when(robotSettingsRepository.findByUid("preview")).thenReturn(Optional.of(RobotSettingsEntity.builder()
                .serviceSettings(published)
                .draftServiceSettings(ServiceSettingsEntity.builder().build())
                .build()));
        assertThat(controller.embedSettings("2", "robot", true, false, "preview"))
                .isEqualTo(new VisitorRestControllerVisitor.EmbedSettings(false, ""));
        // 非 debug 模式忽略 settingsUid，回退到已发布配置
        assertThat(controller.embedSettings("2", "robot", false, false, "preview"))
                .isEqualTo(new VisitorRestControllerVisitor.EmbedSettings(true, "example.com"));
    }

    @Test
    void embedSettingsDefaultsToDisabledWhenNoServiceSettings() {
        AgentEntity agent = mock(AgentEntity.class);
        when(agent.getSettings()).thenReturn(AgentSettingsEntity.builder().build());
        when(agentRepository.findByUid("agent")).thenReturn(Optional.of(agent));

        assertThat(controller.embedSettings("0", "agent", false, false, null))
                .isEqualTo(new VisitorRestControllerVisitor.EmbedSettings(false, ""));
    }

    @Test
    void queryByThreadTopicShouldRejectMissingOrgUid() {
        MessageRequest request = MessageRequest.builder()
                .topic("org/visitor/topic")
                .build();

        ResponseEntity<?> response = controller.queryByThreadTopic(request);

        assertThat(response.getStatusCode().is2xxSuccessful()).isTrue();
        assertThat(response.getBody()).isInstanceOf(JsonResult.class);
        JsonResult<?> body = (JsonResult<?>) response.getBody();
        assertThat(body.getCode()).isEqualTo(500);
        assertThat(body.getMessage()).isEqualTo("orgUid required");
        verifyNoInteractions(messageRestService);
    }

    @Test
    void queryByThreadUidShouldRejectMissingOrgUid() {
        MessageRequest request = MessageRequest.builder()
                .threadUid("thread-1")
                .build();

        ResponseEntity<?> response = controller.queryByThreadUid(request);

        assertThat(response.getStatusCode().is2xxSuccessful()).isTrue();
        assertThat(response.getBody()).isInstanceOf(JsonResult.class);
        JsonResult<?> body = (JsonResult<?>) response.getBody();
        assertThat(body.getCode()).isEqualTo(500);
        assertThat(body.getMessage()).isEqualTo("orgUid required");
        verifyNoInteractions(messageRestService);
    }

    @Test
    void queryByThreadTopicShouldForceVisitorComponentType() {
        MessageRequest request = MessageRequest.builder()
                .orgUid("org-1")
                .visitorUid("visitor-1")
                .build();
        when(messageRestService.queryByOrg(any(MessageRequest.class))).thenReturn(Page.empty());

        ResponseEntity<?> response = controller.queryByThreadTopic(request);

        assertThat(response.getStatusCode().is2xxSuccessful()).isTrue();
        ArgumentCaptor<MessageRequest> captor = ArgumentCaptor.forClass(MessageRequest.class);
        verify(messageRestService).queryByOrg(captor.capture());
        // 服务端强制访客视角过滤，与 chatbox 主聊天列表口径一致（前后端同步升级，无需旧版兼容）
        assertThat(captor.getValue().getComponentType()).isEqualTo(TypeConsts.COMPONENT_TYPE_VISITOR);
    }

    @Test
    void queryByThreadUidShouldForceVisitorComponentType() {
        MessageRequest request = MessageRequest.builder()
                .orgUid("org-1")
                .threadUid("thread-1")
                .build();
        when(messageRestService.queryByOrg(any(MessageRequest.class))).thenReturn(Page.empty());

        ResponseEntity<?> response = controller.queryByThreadUid(request);

        assertThat(response.getStatusCode().is2xxSuccessful()).isTrue();
        ArgumentCaptor<MessageRequest> captor = ArgumentCaptor.forClass(MessageRequest.class);
        verify(messageRestService).queryByOrg(captor.capture());
        assertThat(captor.getValue().getComponentType()).isEqualTo(TypeConsts.COMPONENT_TYPE_VISITOR);
    }

    @Test
    void queryVisitorByUidShouldReturnVisitorResponse() {
        VisitorEntity entity = VisitorEntity.builder()
            .visitorUid("external-visitor-1")
            .nickname("Visitor")
            .email("visitor@test.com")
            .build();
        entity.setUid("visitor-1");
        entity.setOrgUid("org-1");
        VisitorResponse visitor = VisitorResponse.builder()
                .uid("visitor-1")
                .visitorUid("external-visitor-1")
                .nickname("Visitor")
                .email("visitor@test.com")
                .build();
        when(visitorRestService.findByVisitorUidAndOrgUid("external-visitor-1", "org-1")).thenReturn(Optional.of(entity));
        when(visitorRestService.convertToResponse(entity)).thenReturn(visitor);

        ResponseEntity<?> response = controller.queryVisitorByUid("external-visitor-1", "org-1");

        assertThat(response.getStatusCode().is2xxSuccessful()).isTrue();
        assertThat(response.getBody()).isInstanceOf(JsonResult.class);
        JsonResult<?> body = (JsonResult<?>) response.getBody();
        assertThat(body.getCode()).isEqualTo(200);
        assertThat(body.getData()).isEqualTo(visitor);
        verify(visitorRestService).findByVisitorUidAndOrgUid("external-visitor-1", "org-1");
        }

        @Test
        void queryVisitorByUidShouldFallbackToUidWhenVisitorUidMissing() {
            VisitorEntity entity = VisitorEntity.builder()
            .visitorUid("external-visitor-1")
            .nickname("Visitor")
            .build();
            entity.setUid("visitor-1");
            entity.setOrgUid("org-1");
        VisitorResponse visitor = VisitorResponse.builder()
            .uid("visitor-1")
            .visitorUid("external-visitor-1")
            .nickname("Visitor")
            .build();
        when(visitorRestService.findByVisitorUidAndOrgUid("visitor-1", "org-1")).thenReturn(Optional.empty());
        when(visitorRestService.findByUid("visitor-1")).thenReturn(Optional.of(entity));
        when(visitorRestService.convertToResponse(entity)).thenReturn(visitor);

        ResponseEntity<?> response = controller.queryVisitorByUid("visitor-1", "org-1");

        assertThat(response.getStatusCode().is2xxSuccessful()).isTrue();
        assertThat(response.getBody()).isInstanceOf(JsonResult.class);
        JsonResult<?> body = (JsonResult<?>) response.getBody();
        assertThat(body.getCode()).isEqualTo(200);
        assertThat(body.getData()).isEqualTo(visitor);
        verify(visitorRestService).findByVisitorUidAndOrgUid("visitor-1", "org-1");
        verify(visitorRestService).findByUid("visitor-1");
    }

    @Test
        void queryAgentByUidShouldReturnPublicAgentResponse() {
        AgentEntity agent = AgentEntity.builder()
                .uid("agent-1")
                .userUid("user-1")
                .nickname("Agent")
                .agentNo("A001")
                .avatar("/avatars/agent.png")
                .status("AVAILABLE")
            .description("Public profile")
                .build();
        when(agentRestService.findByUid("agent-1")).thenReturn(Optional.of(agent));

        ResponseEntity<?> response = controller.queryAgentByUid("agent-1", "org-1");

        assertThat(response.getStatusCode().is2xxSuccessful()).isTrue();
        assertThat(response.getBody()).isInstanceOf(JsonResult.class);
        JsonResult<?> body = (JsonResult<?>) response.getBody();
        assertThat(body.getCode()).isEqualTo(200);
        assertThat(body.getData()).isInstanceOf(AgentPublicResponse.class);

        AgentPublicResponse agentResponse = (AgentPublicResponse) body.getData();
        assertThat(agentResponse.uid()).isEqualTo("agent-1");
        assertThat(agentResponse.userUid()).isEqualTo("user-1");
        assertThat(agentResponse.nickname()).isEqualTo("Agent");
        assertThat(agentResponse.agentNo()).isEqualTo("A001");
        assertThat(agentResponse.avatar()).isEqualTo("/avatars/agent.png");
        assertThat(agentResponse.status()).isEqualTo("AVAILABLE");
        assertThat(agentResponse.description()).isEqualTo("Public profile");
    }
}