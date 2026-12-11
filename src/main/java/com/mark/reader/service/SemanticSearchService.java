package com.mark.reader.service;

import com.mark.reader.ai.EmbeddingClient;
import com.mark.reader.exception.ValidationException;
import com.mark.reader.model.Book;
import com.mark.reader.model.Excerpt;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * 语义搜索服务：把每本书的书名、作者和书摘拼成“内容画像”，
 * 批量向量化后，在内存中按余弦相似度做检索。
 * <p>
 * 索引采用「懒加载 + 双重检查锁」：第一次搜索时才构建，之后直接走 volatile 快路径；
 * 书库发生变化后，由调用方调用 {@link #invalidate()} 让索引失效，下次搜索再重建。
 * <p>
 * 当前索引只存在内存中，进程重启后的首次搜索会重新向量化；
 * 检索本身是 O(N) 线性扫描，适合个人书库规模，数据量大时应改用向量数据库。
 */
public class SemanticSearchService {

    /** 单本书内容画像的最大字符数，限制 embedding 的输入长度与费用。 */
    private static final int PROFILE_MAX_CHARS = 2000;

    /** 书籍服务，用于取全部书籍。 */
    private final BookService bookService;

    /** 书摘服务，用于按书取书摘来拼内容画像。 */
    private final ExcerptService excerptService;

    /** 向量化客户端，负责把文本转成向量。 */
    private final EmbeddingClient embeddingClient;

    /**
     * 索引快照。volatile 保证构建完成后对其他线程可见；
     * 列表构建完成后只整体替换、不再修改，因此读取时无需加锁。
     */
    private volatile List<BookVector> index = List.of();

    /**
     * @param bookService     书籍服务
     * @param excerptService  书摘服务
     * @param embeddingClient 向量化客户端
     */
    public SemanticSearchService(BookService bookService,
                                 ExcerptService excerptService,
                                 EmbeddingClient embeddingClient) {
        this.bookService = bookService;
        this.excerptService = excerptService;
        this.embeddingClient = embeddingClient;
    }

    /**
     * 语义检索：把查询文本向量化，与索引中每本书的向量计算余弦相似度，
     * 返回得分最高的 topK 本书。
     *
     * @param query 自然语言查询描述，不能为空
     * @param topK  最多返回的条数
     * @return 按相似度降序排列的命中结果；索引为空时返回空列表
     */
    public List<SearchHit> search(String query, int topK) {
        // 空查询没有语义，直接拒绝，避免浪费一次 embedding 调用
        if (query == null || query.isBlank()){
            throw new ValidationException("查询描述不能为空");
        }
        List<BookVector> vectors = index();
        // 书库为空时直接返回，不需要向量化查询文本
        if(vectors.isEmpty()){
            return List.of();
        }
        // 查询文本只向量化一次，后面所有书复用这个向量
        float[] queryVector = embeddingClient.embed(query);

        // 线性扫描全部书向量：个人书库数据量小，简单直观；
        // 数据量大时应换成向量数据库的近似最近邻检索
        return vectors.stream()
                .map(bookVector -> new SearchHit(bookVector.title, cosine(queryVector, bookVector.vector())))
                .sorted(Comparator.comparingDouble(SearchHit::score).reversed())
                .limit(topK)
                .toList();
    }

    /** 一条检索命中：书名 + 相似度得分。 */
    public record SearchHit(String title, double score) {}

    /**
     * 把一本书拼成一段“内容画像”，供向量化使用。
     * <p>
     * 画像由「书名 + 作者 + 全部书摘正文」组成，超过 {@link #PROFILE_MAX_CHARS}
     * 字符时截断，避免单本书输入过长导致 embedding 费用和耗时不可控。
     * <p>
     * 注意：这里每调用一次都会走一次 {@link ExcerptService#listByBook(long)}，
     * 而该方法内部会先查书籍是否存在、再由文件仓储整表读取书摘文件，
     * 相当于每本书两次重复读盘；批量建索引时的问题见 {@link #buildIndex()} 中的 TODO。
     */
    public String buildProfile(Book book){
        // 取这本书的全部书摘；当前实现会触发书籍文件 + 书摘文件的读取
        List<Excerpt> excerpts = excerptService.listByBook(book.getId());
        StringBuilder sb = new StringBuilder();

        // 先放书名和作者，保证没有书摘的书也有基本画像
        sb.append(book.getTitle()).append(" ").append(book.getAuthor());
        for(Excerpt excerpt : excerpts){
            sb.append(" ").append(excerpt.getContent());
        }
        String text = sb.toString();
        // 截断到上限，控制 embedding 的输入长度
        return text.length() < PROFILE_MAX_CHARS ? text : text.substring(0, PROFILE_MAX_CHARS);
    }

    /**
     * 获取索引：懒加载 + 双重检查锁。
     * <p>
     * 第一次调用且索引为空时进入同步块构建；构建完成后通过 volatile 写发布，
     * 后续调用只读 volatile 字段，不产生锁竞争。
     * 如果构建过程中抛异常，index 仍为空，下次调用会重试。
     */
    private List<BookVector> index(){
        List<BookVector> current = index;  // null = 未建；List.of() = 已建但书库为空
        if(!current.isEmpty()){
            return current;  //建好了直接返回(无锁快路径)
        }
        synchronized (this) {
            //双重检查,防止出现同时过前一个检查后排队进入临界区导致重复创建的问题
            if (!index.isEmpty()) {
                return index;
            }
            index = buildIndex();
            return index;
        }
    }

    /**
     * 构建全量索引：读全部书籍 -> 逐本拼内容画像 -> 批量向量化 -> 组装索引条目。
     * <p>
     * 约定 {@link EmbeddingClient#embedBatch(List)} 按输入顺序返回同样数量的向量，
     * 因此可以直接用下标把书和向量对应起来。
     */
    private List<BookVector> buildIndex(){
        List<Book> books = bookService.listAll();
        if(books.isEmpty()){
            return List.of();  //没有书直接返回空集合,省的发次无用的请求
        }

        // TODO 性能：buildProfile 内部会为每本书调用一次 excerptService.listByBook，
        //  文件仓储每次都会把 excerpts.tsv 整表读一遍，形成 N 次重复磁盘 IO；
        //  后续应改为一次性取出全部书摘并按 bookId 分组，再拼画像（先记录，暂不改）。
        List<String> profiles = books.stream().map(this::buildProfile).toList(); //每次都对应一次磁盘IO,需优化
        List<float[]> vectors = embeddingClient.embedBatch(profiles);

        List<BookVector> result = new ArrayList<>(books.size());
        for(int i = 0; i < books.size(); i++){
            // 依赖 embedBatch 的返回顺序与 profiles 一致；数量不一致时 embedding 客户端会先抛异常
            result.add(new BookVector(books.get(i).getId(), books.get(i).getTitle(), vectors.get(i)));
        }
        return result;
    }

    /**
     * 索引条目：bookId 标识书籍（当前检索只用到 title/vector，保留它便于将来增量更新），
     * title 用于结果展示，vector 用于相似度计算。
     */
    private record BookVector(long bookId, String title, float[] vector) {}


    /**
     * 计算两个向量的余弦相似度。
     * <p>
     * 维度不一致说明查询向量和索引向量不是同一个模型产生的，直接抛异常；
     * 零向量没有方向，约定返回 0 而不是 NaN。
     *
     * @return 相似度，范围 [-1, 1]
     */
    private static double cosine(float[] a, float[] b){
        if(a.length != b.length){
            throw  new IllegalArgumentException(
                    "向量维度不一致: " + a.length + " vs " + b.length
            );
        }
        double dot = 0, normA = 0, normB = 0;
        for(int i = 0; i < a.length; i++){
            dot += (double) a[i] * b[i];  //转成double再进行相乘,float相乘会出现精度缺失
            normA += (double) a[i] * a[i];
            normB += (double) b[i] * b[i];
        }
        if(normA == 0 || normB == 0){
            return 0;   // 零向量，相似度无定义，返回 0 而不是 NaN
        }
        return dot / (Math.sqrt(normA) * Math.sqrt(normB));
    }

    /**
     * 书库发生变化后调用，让下次搜索重建索引（缓存里的「写后失效」策略）。
     * <p>
     * 只清空索引引用，不在当前线程重建；若此时正好有构建在进行，
     * 会等它结束后再清空，避免刚建好的索引漏清。
     */
    public void invalidate() {
        synchronized (this) {
            index = null;
        }
    }
}
