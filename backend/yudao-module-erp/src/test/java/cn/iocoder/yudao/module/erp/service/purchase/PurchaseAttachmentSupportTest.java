package cn.iocoder.yudao.module.erp.service.purchase;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class PurchaseAttachmentSupportTest {

    @Test
    void resolveIncomingUrls_prefersProofImagesAndDeduplicates() {
        List<String> urls = PurchaseAttachmentSupport.resolveIncomingUrls(
                Arrays.asList(" https://a.com/1.png ", "", null, "https://a.com/1.png", "https://a.com/2.jpg"),
                "https://legacy.com/old.png");
        assertThat(urls).containsExactly("https://a.com/1.png", "https://a.com/2.jpg");
        assertThat(PurchaseAttachmentSupport.firstUrlOrNull(urls)).isEqualTo("https://a.com/1.png");
    }

    @Test
    void resolveIncomingUrls_emptyListClearsAttachments() {
        List<String> urls = PurchaseAttachmentSupport.resolveIncomingUrls(List.of(), "https://legacy.com/old.png");
        assertThat(urls).isNotNull().isEmpty();
        assertThat(PurchaseAttachmentSupport.firstUrlOrNull(urls)).isNull();
    }

    @Test
    void resolveIncomingUrls_fallsBackToLegacyFileUrlWhenProofImagesNull() {
        assertThat(PurchaseAttachmentSupport.resolveIncomingUrls(null, " https://legacy.com/old.png "))
                .containsExactly("https://legacy.com/old.png");
        assertThat(PurchaseAttachmentSupport.resolveIncomingUrls(null, "   ")).isNull();
    }

    @Test
    void resolveDisplayUrls_fallsBackToFileUrlWhenStoredEmpty() {
        assertThat(PurchaseAttachmentSupport.resolveDisplayUrls(List.of(), "https://legacy.com/old.png"))
                .containsExactly("https://legacy.com/old.png");
        assertThat(PurchaseAttachmentSupport.resolveDisplayUrls(List.of("https://a.com/1.png"), "https://legacy.com/old.png"))
                .containsExactly("https://a.com/1.png");
    }

    @Test
    void resolveIncomingPaymentProofUrls_handlesNullEmptyAndDedup() {
        assertThat(PurchaseAttachmentSupport.resolveIncomingPaymentProofUrls(null)).isNull();
        assertThat(PurchaseAttachmentSupport.resolveIncomingPaymentProofUrls(List.of())).isNotNull().isEmpty();
        assertThat(PurchaseAttachmentSupport.resolveIncomingPaymentProofUrls(
                Arrays.asList(" https://pay.com/1.png ", "", null, "https://pay.com/1.png", "https://pay.com/2.jpg")))
                .containsExactly("https://pay.com/1.png", "https://pay.com/2.jpg");
    }

}
