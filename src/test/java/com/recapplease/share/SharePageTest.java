package com.recapplease.share;

import static org.assertj.core.api.Assertions.assertThat;

import com.recapplease.recap.RecapSummary;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;

class SharePageTest {

    private static final LocalDateTime LAST = LocalDateTime.of(2026, 7, 11, 5, 12, 40);

    @Test
    void describesTheRecap() {
        assertThat(SharePage.description(recap("X", 14, 1860)))
                .isEqualTo("14 sets · 31h at the stage · last one out at 05:12");
        assertThat(SharePage.description(recap("X", 1, 20)))
                .isEqualTo("1 set · 20m at the stage · last one out at 05:12");
    }

    @Test
    void escapesTextAndUrls() {
        SharePage page = new SharePage("https://api.example/?a=1&b=\"2\"", "https://web.example/'><script>/");

        String html = page.preview(recap("\"><script>alert('x')</script> & co", 2, 60));

        assertThat(html).doesNotContain("<script", "'x'", "& co", "b=\"2")
                .contains("content=\"My &quot;&gt;&lt;script&gt;alert(&#39;x&#39;)&lt;/script&gt; &amp; co 2026 recap\"")
                .contains("https://api.example/?a=1&amp;b=&quot;2&quot;/r/abcd1234/image.png")
                .contains("0; url=https://web.example/&#39;&gt;&lt;script&gt;/r/abcd1234\"");
        assertThat(page.notFound()).doesNotContain("<script");
    }

    private static RecapSummary recap(String festival, int sets, int minutes) {
        return new RecapSummary("abcd1234", festival, 2026, sets, minutes, LAST);
    }
}
