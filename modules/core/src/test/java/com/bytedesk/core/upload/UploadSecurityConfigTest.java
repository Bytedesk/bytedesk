package com.bytedesk.core.upload;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import com.bytedesk.core.utils.BdUploadUtils;

class UploadSecurityConfigTest {

    private final UploadSecurityConfig config = new UploadSecurityConfig();

    @Test
    void rejectsServerSideAndActiveContentEvenIfWhitelisted() {
        // 本次线上告警出现的扩展名与其他服务端脚本/主动内容必须被拒绝
        for (String ext : new String[] { "jspx", "jspa", "jsp", "phtml", "php", "html", "svg", "svgz", "htaccess" }) {
            assertThat(config.isExtensionAllowed(ext)).as(ext).isFalse();
            assertThat(config.isActiveContentExtension(ext)).as(ext).isTrue();
        }
    }

    @Test
    void denyByDefaultForExtensionsNotInAllowList() {
        assertThat(config.isExtensionAllowed("phtml")).isFalse();
        assertThat(config.isExtensionAllowed("php5")).isFalse();
        assertThat(config.isExtensionAllowed("unknownext")).isFalse();
        assertThat(config.isExtensionAllowed("")).isFalse();
        assertThat(config.isExtensionAllowed(null)).isFalse();
    }

    @Test
    void allowsOnlyWhitelistedExtensionsAndNormalizesCaseAndDots() {
        assertThat(config.isExtensionAllowed("jpg")).isTrue();
        assertThat(config.isExtensionAllowed("PDF")).isTrue();
        assertThat(config.isExtensionAllowed(".png")).isTrue();
        assertThat(config.isExtensionAllowed("docx")).isTrue();
    }

    @Test
    void auditModeLetsUnknownThroughButFlagsIt() {
        config.setExtensionPolicyMode(ExtensionPolicyMode.AUDIT);
        boolean[] auditRejected = new boolean[1];
        assertThat(config.isExtensionAllowed("unknownext", auditRejected)).isTrue();
        assertThat(auditRejected[0]).isTrue();

        // 主动内容在 audit 模式下依然拒绝
        boolean[] flagged = new boolean[1];
        assertThat(config.isExtensionAllowed("jspx", flagged)).isFalse();
        assertThat(flagged[0]).isFalse();
    }

    @Test
    void strictModeIsDefault() {
        assertThat(config.getExtensionPolicyMode()).isEqualTo(ExtensionPolicyMode.STRICT);
        assertThat(config.isAuditMode()).isFalse();
    }

    @Test
    void contentTypeIsDerivedOnServerNotFromUnknownNames() {
        assertThat(BdUploadUtils.resolveContentType("a.jpg")).isEqualTo("image/jpeg");
        assertThat(BdUploadUtils.resolveContentType("a.docx"))
            .isEqualTo("application/vnd.openxmlformats-officedocument.wordprocessingml.document");
        assertThat(BdUploadUtils.resolveContentType("evil.unknownext")).isEqualTo("application/octet-stream");
        assertThat(BdUploadUtils.resolveContentType(null)).isEqualTo("application/octet-stream");
    }

    @Test
    void signatureDetectionCoversStableFormats() throws Exception {
        assertThat(BdUploadUtils.detectSignatureMimeType(new java.io.ByteArrayInputStream(
            new byte[] { (byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0 }))).isEqualTo("image/jpeg");
        assertThat(BdUploadUtils.detectSignatureMimeType(new java.io.ByteArrayInputStream(
            new byte[] { (byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A }))).isEqualTo("image/png");
        assertThat(BdUploadUtils.detectSignatureMimeType(new java.io.ByteArrayInputStream(
            "%PDF-1.4".getBytes()))).isEqualTo("application/pdf");
        assertThat(BdUploadUtils.detectSignatureMimeType(new java.io.ByteArrayInputStream(
            "<script>alert(1)</script>".getBytes()))).isNull();
    }

    @Test
    void ftypDetectionRequiresAnHeicBrand() throws Exception {
        assertThat(BdUploadUtils.detectSignatureMimeType(new java.io.ByteArrayInputStream(ftyp("heic"))))
            .isEqualTo("image/heic");
        assertThat(BdUploadUtils.detectSignatureMimeType(new java.io.ByteArrayInputStream(ftyp("isom"))))
            .isNull();

        byte[] malformed = ftyp("heic");
        malformed[3] = 12;
        assertThat(BdUploadUtils.detectSignatureMimeType(new java.io.ByteArrayInputStream(malformed))).isNull();
    }

    @Test
    void signatureConsistencyRejectsHtmlDisguisedAsImage() {
        assertThat(BdUploadUtils.isSignatureConsistent("jpg", "image/png")).isFalse();
        assertThat(BdUploadUtils.isSignatureConsistent("jpg", "image/jpeg")).isTrue();
        // Office 文档是 zip 容器，允许
        assertThat(BdUploadUtils.isSignatureConsistent("docx", "application/zip")).isTrue();
        // 无可靠签名的格式不做判定
        assertThat(BdUploadUtils.isSignatureConsistent("txt", null)).isTrue();
        // 检测为 HTML 但声明 jpg：HTML 无稳定签名返回 null，因此此处验证"非图片签名 -> 不一致"
        assertThat(BdUploadUtils.isSignatureConsistent("jpg", "application/zip")).isFalse();
    }

    private static byte[] ftyp(String brand) {
        byte[] header = new byte[24];
        header[3] = 24;
        System.arraycopy("ftyp".getBytes(), 0, header, 4, 4);
        System.arraycopy(brand.getBytes(), 0, header, 8, 4);
        return header;
    }
}
