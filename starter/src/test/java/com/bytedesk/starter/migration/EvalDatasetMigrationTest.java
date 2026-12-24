package com.bytedesk.starter.migration;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;
import java.util.UUID;

import javax.sql.DataSource;

import org.hamcrest.Matchers;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.DependsOn;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabase;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseBuilder;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseType;
import org.springframework.orm.jpa.JpaTransactionManager;
import org.springframework.orm.jpa.LocalContainerEntityManagerFactoryBean;
import org.springframework.orm.jpa.vendor.HibernateJpaVendorAdapter;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.EnableTransactionManagement;

import com.bytedesk.ai.evaluation.dataset.EvalDatasetRepository;
import com.bytedesk.ai.evaluation.dataset.EvalDatasetRestController;
import com.bytedesk.ai.evaluation.dataset.EvalDatasetService;
import com.bytedesk.ai.evaluation.dataset.EvalDatasetVersionRepository;
import com.bytedesk.core.config.JpaAuditingConfig;
import com.bytedesk.core.exception.handler.GlobalExceptionHandler;
import com.bytedesk.core.rbac.auth.AuthService;
import com.bytedesk.core.rbac.organization.OrganizationEntity;
import com.bytedesk.core.rbac.user.UserEntity;
import com.bytedesk.core.uid.UidUtils;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import jakarta.persistence.EntityManagerFactory;
import liquibase.integration.spring.SpringLiquibase;

@SpringJUnitConfig(EvalDatasetMigrationTest.Config.class)
class EvalDatasetMigrationTest {

    private static final String API = "/api/v1/eval/datasets";
    private static final String TASKS = """
            [{"id":"hours","input":"When does support open?","expectedAnswer":"09:00 UTC on weekdays"}]""";

    @Configuration
    @EnableTransactionManagement
    @EnableMethodSecurity
    @EnableJpaRepositories(basePackageClasses = EvalDatasetRepository.class)
    @Import({EvalDatasetRestController.class, EvalDatasetService.class, JpaAuditingConfig.class})
    static class Config {

        @Bean(destroyMethod = "shutdown")
        EmbeddedDatabase dataSource() {
            return new EmbeddedDatabaseBuilder().generateUniqueName(true)
                    .setType(EmbeddedDatabaseType.H2).build();
        }

        @Bean
        SpringLiquibase evalLiquibase(DataSource dataSource) {
            SpringLiquibase migration = new SpringLiquibase();
            migration.setDataSource(dataSource);
            migration.setChangeLog("classpath:db/changelog/migration/261223_add_eval_dataset_tables.xml");
            return migration;
        }

        @Bean
        @DependsOn("evalLiquibase")
        LocalContainerEntityManagerFactoryBean entityManagerFactory(DataSource dataSource) {
            var factory = new LocalContainerEntityManagerFactoryBean();
            factory.setDataSource(dataSource);
            factory.setPackagesToScan(EvalDatasetRepository.class.getPackageName());
            factory.setJpaVendorAdapter(new HibernateJpaVendorAdapter());
            // 与所有 profile 的 spring.jpa.hibernate.ddl-auto=update 保持一致：Liquibase 先建表，
            // Hibernate 再按实体对齐。若实体映射与迁移列类型不兼容（如 @Lob 在 PostgreSQL 上期望 oid），
            // 这里会像生产启动一样失败。
            factory.setJpaPropertyMap(Map.of("hibernate.hbm2ddl.auto", "update",
                    "hibernate.physical_naming_strategy",
                    "org.hibernate.boot.model.naming.PhysicalNamingStrategySnakeCaseImpl"));
            return factory;
        }

        @Bean
        JpaTransactionManager transactionManager(EntityManagerFactory factory) {
            return new JpaTransactionManager(factory);
        }

        @Bean
        ObjectMapper objectMapper() {
            return new ObjectMapper();
        }
    }

    @MockitoBean
    private AuthService auth;
    @MockitoBean
    private UidUtils uidUtils;
    @Autowired
    private EvalDatasetRestController controller;
    @Autowired
    private EvalDatasetVersionRepository versions;
    @Autowired
    private EvalDatasetRepository datasets;
    @Autowired
    private DataSource dataSource;
    @Autowired
    private ObjectMapper mapper;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        versions.deleteAllInBatch();
        datasets.deleteAllInBatch();
        when(uidUtils.getUid()).thenAnswer(invocation -> UUID.randomUUID().toString());
        mvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler()).build();
        authenticate("org-a", "ROBOT_READ", "ROBOT_CREATE", "ROBOT_UPDATE", "ROBOT_DELETE");
    }

    @AfterEach
    void clearAuthentication() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void publishesPersistedTasksAndCopiesThemIntoANewDraft() throws Exception {
        JsonNode created = createDataset();
        String datasetUid = created.at("/dataset/uid").asText();
        String versionUid = created.at("/latestVersion/uid").asText();
        JsonNode sample;
        try (var input = new ClassPathResource("evaluation/synthetic-text-support-tasks.json").getInputStream()) {
            sample = mapper.readTree(input);
        }
        String tasks = mapper.writeValueAsString(sample);
        String largeTasks = tasks.replace("09:00", "09:00 " + "x".repeat(70_000));
        mvc.perform(jsonPost("/versions/update/tasks", Map.of("versionUid", versionUid, "tasksJson", largeTasks)))
                .andExpect(status().isOk());
        mvc.perform(get(API + "/query/uid").param("uid", datasetUid))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.latestVersion.tasksJson").value(largeTasks));
        mvc.perform(jsonPost("/versions/update/tasks", Map.of("versionUid", versionUid, "tasksJson", tasks)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.taskCount").value(3));
        mvc.perform(jsonPost("/versions/publish", Map.of("versionUid", versionUid)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.latestVersion.status").value("PUBLISHED"))
                .andExpect(jsonPath("$.data.latestVersion.contentHash").value(Matchers.matchesPattern("[a-f0-9]{64}")));
        mvc.perform(jsonPost("/versions/update/tasks", Map.of("versionUid", versionUid, "tasksJson", "[]")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.data.errorCode").value("EVAL_VERSION_IMMUTABLE"));
        mvc.perform(jsonPost("/versions/create", Map.of("datasetUid", datasetUid)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.latestVersion.tasksJson").value(tasks))
                .andExpect(jsonPath("$.data.latestVersion.status").value("DRAFT"))
                .andExpect(jsonPath("$.data.latestVersion.versionNumber").value(2));
    }

    @Test
    void rejectsCrossOrganizationReadsAndWritesAndHidesDeletedData() throws Exception {
        JsonNode created = createDataset();
        String datasetUid = created.at("/dataset/uid").asText();
        String versionUid = created.at("/latestVersion/uid").asText();
        authenticate("org-b", "ROBOT_READ", "ROBOT_UPDATE", "ROBOT_DELETE");
        mvc.perform(get(API + "/query/org").param("orgUid", "org-a"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.totalElements").value(0));
        mvc.perform(get(API + "/query/uid").param("uid", datasetUid).param("orgUid", "org-a"))
                .andExpect(status().isNotFound());
        mvc.perform(jsonPost("/versions/update/tasks",
                Map.of("versionUid", versionUid, "orgUid", "org-a", "tasksJson", TASKS)))
                .andExpect(status().isNotFound());
        mvc.perform(jsonPost("/delete", Map.of("uid", datasetUid, "orgUid", "org-a")))
                .andExpect(status().isNotFound());

        authenticate("org-a", "ROBOT_READ");
        mvc.perform(jsonPost("/delete", Map.of("uid", datasetUid))).andExpect(status().isForbidden());
        mvc.perform(get(API + "/query/uid").param("uid", datasetUid))
                .andExpect(status().isOk()).andExpect(jsonPath("$.data.latestVersion.taskCount").value(0));

        authenticate("org-a", "ROBOT_READ", "ROBOT_UPDATE", "ROBOT_DELETE");
        mvc.perform(jsonPost("/delete", Map.of("uid", datasetUid))).andExpect(status().isOk());
        mvc.perform(get(API + "/query/uid").param("uid", datasetUid)).andExpect(status().isNotFound());
        mvc.perform(jsonPost("/versions/update/tasks", Map.of("versionUid", versionUid, "tasksJson", TASKS)))
                .andExpect(status().isNotFound());
    }

    @Test
    void migrationEnforcesUniqueVersionNumberPerDataset() throws Exception {
        String datasetUid = createDataset().at("/dataset/uid").asText();
        var jdbc = new JdbcTemplate(dataSource);
        assertThrows(DuplicateKeyException.class, () -> jdbc.update("""
                INSERT INTO bytedesk_ai_eval_dataset_ver
                    (uuid, org_uid, dataset_uid, version_number, status, tasks_json)
                VALUES (?, 'org-a', ?, 1, 'DRAFT', '[]')
                """, UUID.randomUUID().toString(), datasetUid));
    }

    private JsonNode createDataset() throws Exception {
        byte[] response = mvc.perform(jsonPost("/create", Map.of("name", "Support hours")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        return mapper.readTree(response).path("data");
    }

    private MockHttpServletRequestBuilder jsonPost(String path, Map<String, String> body) throws Exception {
        return post(API + path).contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsBytes(body));
    }

    private void authenticate(String orgUid, String... authorities) {
        when(auth.requireUser()).thenReturn(UserEntity.builder().uid("actor")
                .currentOrganization(OrganizationEntity.builder().uid(orgUid).build()).build());
        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken("actor", null, authorities));
    }
}
