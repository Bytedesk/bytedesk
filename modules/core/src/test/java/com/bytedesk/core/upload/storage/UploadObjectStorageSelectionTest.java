package com.bytedesk.core.upload.storage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;

import java.nio.file.Path;
import java.util.Iterator;
import java.util.List;
import java.util.function.Supplier;
import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.modelmapper.ModelMapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;

import com.bytedesk.core.config.properties.BytedeskProperties;
import com.bytedesk.core.rbac.auth.AuthService;
import com.bytedesk.core.uid.UidUtils;
import com.bytedesk.core.upload.UploadEntity;
import com.bytedesk.core.upload.UploadRepository;
import com.bytedesk.core.upload.UploadRequest;
import com.bytedesk.core.upload.UploadRestService;
import com.bytedesk.core.upload.UploadSecurityConfig;
import com.bytedesk.core.upload.UploadSecurityLogger;
import com.bytedesk.core.upload.UploadValidationService;

import org.springframework.web.multipart.MultipartFile;

/**
 * 企业版上下文同时存在多个 {@link UploadObjectStorage} 实现（core 的 S3 + enterprise 的腾讯云 COS）时，
 * UploadRestService 必须按 isEnabled() 选择实现，而不是因多个候选者抛 NoUniqueBeanDefinitionException 或选错实现。
 *
 * <p>Spring 7 的 ObjectProvider.stream() 按 bean 名逐个解析，多个实现共存不会抛异常；
 * 此处用同语义的 stub 模拟两个实现。
 */
class UploadObjectStorageSelectionTest {

    private UploadRestService uploadRestService;

    private StubObjectStorage s3Storage;

    private StubObjectStorage cosStorage;

    @BeforeEach
    void setUp() {
        s3Storage = new StubObjectStorage("s3");
        cosStorage = new StubObjectStorage("cos");

        uploadRestService = new UploadRestService(
                Path.of("target/test-uploads"),
                mock(UidUtils.class),
                new ModelMapper(),
                mock(UploadRepository.class),
                new BytedeskProperties(),
                mock(AuthService.class),
                new UploadSecurityConfig(),
                mock(UploadSecurityLogger.class),
                mock(UploadValidationService.class),
                providerOf(),
                providerOf(s3Storage, cosStorage));
    }

    @SafeVarargs
    private static <T> ObjectProvider<T> providerOf(T... beans) {
        List<T> list = List.of(beans);
        return new ObjectProvider<>() {
            @Override
            public Iterator<T> iterator() {
                return list.iterator();
            }

            @Override
            public Stream<T> stream() {
                return list.stream();
            }

            @Override
            public Stream<T> orderedStream() {
                return list.stream();
            }

            @Override
            public T getObject(Object... args) {
                if (list.isEmpty()) {
                    throw new IllegalStateException("no bean");
                }
                return list.get(0);
            }

            @Override
            public T getObject() {
                return getObject(new Object[0]);
            }

            @Override
            public T getIfAvailable() {
                return list.isEmpty() ? null : list.get(0);
            }

            @Override
            public T getIfAvailable(Supplier<T> defaultSupplier) {
                T value = getIfAvailable();
                return value != null ? value : defaultSupplier.get();
            }

            @Override
            public T getIfUnique() {
                return list.size() == 1 ? list.get(0) : null;
            }

            @Override
            public T getIfUnique(Supplier<T> defaultSupplier) {
                T value = getIfUnique();
                return value != null ? value : defaultSupplier.get();
            }
        };
    }

    @Test
    void selectsEnabledImplementationWhenMultipleCandidatesExist() {
        s3Storage.enabled = false;
        cosStorage.enabled = true;
        Resource cosResource = new ClassPathResource("cos-object");
        cosStorage.tryLoadResult = cosResource;

        UploadEntity upload = new UploadEntity();
        upload.setFileUrl("https://bucket.cos.ap-shanghai.myqcloud.com/images/a.png");
        upload.setFileName("a.png");

        Resource resource = uploadRestService.loadAsResource(upload);

        assertSame(cosResource, resource);
        assertEquals(0, s3Storage.tryLoadCalls, "未启用的 S3 实现不应被调用");
        assertEquals(1, cosStorage.tryLoadCalls);
    }

    @Test
    void doesNotCallDisabledImplementationsWhenNoneEnabled() {
        s3Storage.enabled = false;
        cosStorage.enabled = false;

        UploadEntity upload = new UploadEntity();
        upload.setFileUrl("https://bucket.cos.ap-shanghai.myqcloud.com/images/a.png");
        upload.setFileName("a.png");

        // 两实现均未启用：tryLoad 直接返回 null，不访问任何对象存储，回落本地磁盘查找后抛未找到
        assertThrows(UploadStorageFileNotFoundException.class, () -> uploadRestService.loadAsResource(upload));
        assertEquals(0, s3Storage.tryLoadCalls);
        assertEquals(0, cosStorage.tryLoadCalls);
    }

    /** 轻量 stub：记录 enabled 与 tryLoad 调用次数 */
    private static class StubObjectStorage implements UploadObjectStorage {

        private final String name;

        private boolean enabled;

        private Resource tryLoadResult;

        private int tryLoadCalls;

        StubObjectStorage(String name) {
            this.name = name;
        }

        @Override
        public boolean isEnabled() {
            return enabled;
        }

        @Override
        public String upload(MultipartFile file, String fileName, UploadRequest request) {
            throw new UnsupportedOperationException(name);
        }

        @Override
        public Resource tryLoad(String fileUrl) {
            tryLoadCalls++;
            return tryLoadResult;
        }

        @Override
        public void download(String objectPath, Path targetFile) {
            throw new UnsupportedOperationException(name);
        }
    }
}
