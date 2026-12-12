package com.mark.reader.service;


import com.mark.reader.ai.EmbeddingClient;
import com.mark.reader.ai.SiliconFlowEmbeddingClient;
import com.mark.reader.repository.BookRepository;
import com.mark.reader.repository.ExcerptRepository;
import com.mark.reader.repository.file.FileBookRepository;
import com.mark.reader.repository.file.FileExcerptRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.web.client.RestClient;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;

/**
 * 语义检索质量评测。
 * <p>
 * 不是单元测试，是集成评测：需要真实 API，靠环境变量开关。
 * 输出每条用例的期望书名、实际排名与 Top1 相似度，末尾给出 Top-5 命中率与 Top-1 准确率。
 * <p>
 * 报告里的标记用 {@code [OK]} / {@code [MISS]} 而不是勾叉符号：
 * Windows 控制台默认 GBK，Unicode 符号会显示成问号，看上去像测试失败。
 */
@EnabledIfEnvironmentVariable(named = "SILICONFLOW_API_KEY", matches = ".+")
class SemanticSearchEvalTest {

    /** 取回前 K 名参与命中判定 */
    private static final int TOP_K = 5;

    @Test
    void evaluate() throws IOException {
        SemanticSearchService service = buildService();
        List<String[]> cases = loadCases();

        int hitTopK = 0;
        int hitTop1 = 0;
        int total = 0;
        List<String> report = new ArrayList<>();

        for (String[] one : cases) {
            String query = one[0];
            String expected = one.length > 1 ? one[1] : "";
            List<SemanticSearchService.SearchHit> hits = service.search(query, TOP_K);

            // 负样本：书库里没有对应书，只看最高分，用来判断能否设分数阈值
            if (expected.isBlank()) {
                String top = hits.isEmpty()
                        ? "(空)"
                        : String.format("《%s》 %.3f", hits.get(0).title(), hits.get(0).score());
                report.add("[负样本] " + query + " → Top1 " + top);
                continue;
            }

            total++;
            int rank = rankOf(hits, expected);
            boolean ok = rank > 0;
            if (ok) {
                hitTopK++;
            }
            if (rank == 1) {
                hitTop1++;
            }
            report.add((ok ? "[OK]  " : "[MISS]") + " " + query
                    + "\n    期望《" + expected + "》，实际第 " + (rank > 0 ? rank : "未进 Top-" + TOP_K) + " 名"
                    + "，Top1《" + (hits.isEmpty() ? "" : hits.get(0).title()) + "》"
                    + String.format("%.3f", hits.isEmpty() ? 0.0 : hits.get(0).score()));
        }

        report.forEach(System.out::println);
        System.out.println("=== Top-" + TOP_K + " 命中率：" + hitTopK + "/" + total + percent(hitTopK, total)
                + " | Top-1 准确率：" + hitTop1 + "/" + total + percent(hitTop1, total) + " ===");
    }

    private static String percent(int hit, int total) {
        return total == 0 ? "" : String.format(" = %.0f%%", hit * 100.0 / total);
    }

    private static int rankOf(List<SemanticSearchService.SearchHit> hits, String title) {
        for (int i = 0; i < hits.size(); i++) {
            if (hits.get(i).title().equals(title)) {
                return i + 1;
            }
        }
        return -1;
    }

    /**
     * 手动装配：Main 不是 @SpringBootApplication，这里不能依赖容器。
     * <p>
     * 开头的 key 打印是前置检查：401 排查过一次，原因是窗口里的 key 与预期不符，
     * 先打印长度和前三位，能一眼看出「值对不对」，而不是去怀疑代码。
     */
    private static SemanticSearchService buildService() {
        String key = System.getenv("SILICONFLOW_API_KEY");
        System.out.println("[eval] key: len=" + (key == null ? "null" : key.length())
                + " head=" + (key == null || key.length() < 3 ? "?" : key.substring(0, 3)));

        Path dataDir = Path.of("data-seed");
        BookRepository bookRepository = new FileBookRepository(dataDir);
        ExcerptRepository excerptRepository = new FileExcerptRepository(dataDir);
        Clock clock = Clock.systemDefaultZone();
        BookService bookService = new BookService(bookRepository, clock);
        ExcerptService excerptService = new ExcerptService(excerptRepository, bookRepository, clock);

        RestClient restClient = RestClient.builder()
                .baseUrl("https://api.siliconflow.cn/v1")
                .defaultHeader("Authorization", "Bearer " + key)
                .build();

        EmbeddingClient client = new SiliconFlowEmbeddingClient(restClient, "BAAI/bge-m3");

        return new SemanticSearchService(bookService, excerptService, client);
    }

    private static List<String[]> loadCases() throws IOException {
        List<String> lines = Files.readAllLines(
                Path.of("src/test/resources/search-eval.tsv"), StandardCharsets.UTF_8);
        List<String[]> cases = new ArrayList<>();
        // 跳过表头
        for (int i = 1; i < lines.size(); i++) {
            String line = lines.get(i);
            if (line.isBlank()) {
                continue;
            }
            // 保留末尾空串，负样本的期望值为空
            cases.add(line.split("\t", -1));
        }
        return cases;
    }
}
