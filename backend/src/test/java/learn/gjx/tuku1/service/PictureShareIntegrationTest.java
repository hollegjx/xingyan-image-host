package learn.gjx.tuku1.service;

import learn.gjx.tuku1.config.*;
import learn.gjx.tuku1.exception.BusinessException;
import learn.gjx.tuku1.manager.*;
import learn.gjx.tuku1.manager.cache.PictureListRevision;
import learn.gjx.tuku1.manager.space.PictureAccessManager;
import learn.gjx.tuku1.mapper.UserMapper;
import learn.gjx.tuku1.model.entity.User;
import learn.gjx.tuku1.model.vo.PictureShareVO;
import org.junit.jupiter.api.*;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.*;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PictureShareIntegrationTest {
    static ConfigurableApplicationContext app;
    static JdbcTemplate jdbc;
    static final AtomicInteger sequence = new AtomicInteger();
    static final String PREFIX = "https://public-test-1250000000.cos.ap-nanjing.myqcloud.com/public/share/";
    PictureShareService service;
    PictureShareStore store;
    FileManager files;
    PictureFileCleanupManager cleanup;

    @BeforeAll static void start() throws Exception {
        app = new SpringApplicationBuilder(TestApplication.class).web(WebApplicationType.NONE).run(
            "--spring.config.location=optional:classpath:publication-empty.yml", "--spring.session.store-type=none",
            "--spring.datasource.url=jdbc:h2:mem:share;MODE=MySQL;NON_KEYWORDS=USER;DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=10000",
            "--spring.datasource.driver-class-name=org.h2.Driver", "--spring.datasource.username=sa", "--spring.datasource.password=",
            "--mybatis-plus.configuration.map-underscore-to-camel-case=false", "--mybatis-plus.global-config.db-config.logic-delete-field=isDelete",
            "--picture.share.reconcile-delay-ms=3600000", "--logging.level.root=WARN");
        jdbc = app.getBean(JdbcTemplate.class);
        for (String file : Arrays.asList("sql/create_sql.sql", "sql/alter_public_file_cleanup.sql",
                "sql/alter_picture_submission.sql", "sql/alter_picture_share.sql")) {
            String ddl = new String(Files.readAllBytes(Paths.get(file)), StandardCharsets.UTF_8)
                .replaceFirst("(?i)use\\s+tuku\\s*;", "")
                .replaceAll("(?i)\\s+collate\\s*=?\\s*utf8mb4_(unicode_ci|bin)", "")
                .replaceAll("(?i)\\s+comment\\s*=?\\s*'[^']*'", "")
                .replaceAll("(?i)NOT NULL\\s+ON UPDATE CURRENT_TIMESTAMP", "ON UPDATE CURRENT_TIMESTAMP NOT NULL")
                .replace("ENGINE=InnoDB", "").replace("DEFAULT CHARSET=utf8mb4", "");
            new ResourceDatabasePopulator(new ByteArrayResource(ddl.getBytes(StandardCharsets.UTF_8))).execute(app.getBean(javax.sql.DataSource.class));
        }
    }
    @AfterAll static void stop() { if (app != null) app.close(); }

    @BeforeEach void resetData() {
        for (String table : Arrays.asList("picture_share", "picture_submission", "public_file_cleanup", "picture", "space_user", "space", "user"))
            jdbc.update("DELETE FROM " + table);
        for (long id = 1; id <= 5; id++)
            jdbc.update("INSERT INTO user(id,userName,userAccount,userPassword,userRole) VALUES(?,'fixture',?,?,?)", id, "fixture-" + id, "unused", id == 5 ? 1 : 0);
        jdbc.update("INSERT INTO space(id,spaceName,spaceType,userId,totalSize,totalCount) VALUES(10,'personal',0,1,123,1),(20,'team',1,1,123,1)");
        jdbc.update("INSERT INTO space_user(spaceId,userId,spaceRole) VALUES(20,1,'admin'),(20,2,'viewer'),(20,3,'editor'),(20,4,'admin')");
        for (long id : new long[]{10, 20})
            jdbc.update("INSERT INTO picture(id,spaceId,userId,uploadStatus,reviewStatus,name,url,originalUrl,thumbnailUrl,picSize,picWidth,picHeight,picFormat)"
                + " VALUES(?,?,1,1,1,?,?,?,?,123,12,10,'jpg')", id, id, "name-" + id, "private-display-" + id, "private-original-" + id, "private-thumbnail-" + id);
        service = app.getBean(PictureShareService.class); store = app.getBean(PictureShareStore.class);
        files = app.getBean(FileManager.class); cleanup = app.getBean(PictureFileCleanupManager.class);
        reset(files);
        when(files.copyPrivateForShare(any())).thenAnswer(i -> copy());
    }

    String copy() {
        String hex = String.format("%064x", sequence.incrementAndGet());
        String url = PREFIX + hex + ".webp";
        cleanup.registerUpload(Collections.singletonList(url));
        return url;
    }
    User user(long id) { return app.getBean(UserMapper.class).selectById(id); }
    long count(String sql, Object... args) { return jdbc.queryForObject(sql, Long.class, args); }
    boolean cleanupDue(String url) { return count("SELECT COUNT(*) FROM public_file_cleanup WHERE url=? AND nextAttemptTime<=?", url, new Date(System.currentTimeMillis() + 1000)) == 1; }

    @Test void ownerCreatesOneShareAndRepeatReturnsSameLinkWithoutCopying() {
        PictureShareVO first = service.create(10L, user(1));
        assertTrue(first.getUrl().startsWith(PREFIX));
        assertEquals(10L, first.getPictureId()); assertEquals("name-10", first.getPictureName()); assertEquals(0, first.getSpaceType());
        assertEquals(0, count("SELECT COUNT(*) FROM public_file_cleanup"), "upload receipt must be adopted");
        PictureShareVO again = service.create(10L, user(1));
        assertEquals(first.getUrl(), again.getUrl());
        verify(files, times(1)).copyPrivateForShare(any());
        assertEquals(first.getUrl(), service.get(10L, user(1)).getUrl());
        assertEquals("private-display-10", jdbc.queryForObject("SELECT sourceUrl FROM picture_share WHERE pictureId=10", String.class));
    }

    @Test void onlyPersonalOwnerOrTeamAdminCanManageShares() {
        assertThrows(BusinessException.class, () -> service.create(10L, user(5)), "site admin is not space owner");
        assertThrows(BusinessException.class, () -> service.create(10L, user(2)));
        assertThrows(BusinessException.class, () -> service.create(20L, user(2)), "viewer");
        assertThrows(BusinessException.class, () -> service.create(20L, user(3)), "editor");
        assertThrows(BusinessException.class, () -> service.create(20L, user(5)), "site admin without membership");
        verify(files, never()).copyPrivateForShare(any());
        assertNotNull(service.create(20L, user(4)));
        assertThrows(BusinessException.class, () -> service.get(20L, user(3)));
        assertThrows(BusinessException.class, () -> service.revoke(20L, user(3)));
        assertEquals(1, count("SELECT COUNT(*) FROM picture_share"));
    }

    @Test void revokeRemovesRowAndQueuesCopyForDeletion() {
        String url = service.create(10L, user(1)).getUrl();
        assertTrue(service.revoke(10L, user(1)));
        assertEquals(0, count("SELECT COUNT(*) FROM picture_share"));
        assertTrue(cleanupDue(url));
        assertNull(service.get(10L, user(1)));
        assertFalse(service.revoke(10L, user(1)));
    }

    @Test void pictureWithoutDisplayVariantIsRejected() {
        jdbc.update("UPDATE picture SET url=originalUrl WHERE id=10");
        assertThrows(BusinessException.class, () -> service.create(10L, user(1)));
        verify(files, never()).copyPrivateForShare(any());
    }

    @Test void sourceChangedDuringCopyDiscardsCopy() {
        when(files.copyPrivateForShare(any())).thenAnswer(i -> {
            String url = copy();
            jdbc.update("UPDATE picture SET url='private-display-replaced' WHERE id=10");
            return url;
        });
        assertThrows(BusinessException.class, () -> service.create(10L, user(1)));
        assertEquals(0, count("SELECT COUNT(*) FROM picture_share"));
        assertEquals(1, count("SELECT COUNT(*) FROM public_file_cleanup WHERE url LIKE ? AND nextAttemptTime<=?", PREFIX + "%", new Date(System.currentTimeMillis() + 1000)));
    }

    @Test void concurrentCreatesKeepOneShareAndDiscardExtraCopy() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(2); CyclicBarrier gate = new CyclicBarrier(2);
        try {
            List<Future<PictureShareVO>> results = Arrays.asList(
                pool.submit(() -> { gate.await(); return service.create(10L, user(1)); }),
                pool.submit(() -> { gate.await(); return service.create(10L, user(1)); }));
            String a = results.get(0).get(10, TimeUnit.SECONDS).getUrl(), b = results.get(1).get(10, TimeUnit.SECONDS).getUrl();
            assertEquals(a, b);
            assertEquals(1, count("SELECT COUNT(*) FROM picture_share"));
            long copies = mockingDetails(files).getInvocations().stream().filter(i -> i.getMethod().getName().equals("copyPrivateForShare")).count();
            assertEquals(copies - 1, count("SELECT COUNT(*) FROM public_file_cleanup WHERE url LIKE ?", PREFIX + "%"));
        } finally { pool.shutdownNow(); }
    }

    @Test void reconcileRevokesSharesOfReplacedDeletedOrOrphanedPictures() {
        String replaced = service.create(10L, user(1)).getUrl();
        String deleted = service.create(20L, user(1)).getUrl();
        jdbc.update("UPDATE picture SET url='private-display-new' WHERE id=10");
        jdbc.update("UPDATE picture SET isDelete=1 WHERE id=20");
        store.revokeStale();
        assertEquals(0, count("SELECT COUNT(*) FROM picture_share"));
        assertTrue(cleanupDue(replaced)); assertTrue(cleanupDue(deleted));
    }

    @Test void reconcileRevokesWhenPersonalSpaceOwnerIsDisabled() {
        String url = service.create(10L, user(1)).getUrl();
        String team = service.create(20L, user(4)).getUrl();
        jdbc.update("UPDATE user SET isDelete=1 WHERE id=1");
        store.revokeStale();
        assertTrue(cleanupDue(url));
        assertFalse(cleanupDue(team), "team shares belong to the team, not its creator");
        assertEquals(1, count("SELECT COUNT(*) FROM picture_share WHERE pictureId=20"));
    }

    @Test void listShowsPersonalAndAdministeredTeamShares() {
        service.create(10L, user(1)); service.create(20L, user(4));
        assertEquals(2, service.listManageable(1, 10, user(1)).getTotal());
        List<PictureShareVO> admin4 = service.listManageable(1, 10, user(4)).getRecords();
        assertEquals(1, admin4.size()); assertEquals(20L, admin4.get(0).getPictureId());
        assertEquals(0, service.listManageable(1, 10, user(3)).getTotal());
        assertThrows(BusinessException.class, () -> service.listManageable(1, 50, user(1)));
    }

    @TestConfiguration @EnableAutoConfiguration
    @Import({MybatisPlusConfig.class, PictureServicePublication.class, PictureShareService.class, PictureShareStore.class,
            PictureAccessManager.class, PictureFileCleanupManager.class, PictureListRevision.class})
    static class TestApplication {
        @Bean static org.springframework.beans.factory.config.BeanFactoryPostProcessor externalStorage() {
            return f -> { f.registerSingleton("fileManager", mock(FileManager.class)); f.registerSingleton("privatePictureFileManager", mock(PrivatePictureFileManager.class)); f.registerSingleton("storage", mock(CosManager.class)); };
        }
        @Bean CosClientConfig config() { CosClientConfig c = mock(CosClientConfig.class); when(c.getBucket()).thenReturn("public-test-1250000000"); when(c.getRegion()).thenReturn("ap-nanjing"); return c; }
    }
}
