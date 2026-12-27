package com.atguigu.java.ai.langchain4j.service;

import com.atguigu.java.ai.langchain4j.bean.DoctorSessionScope;
import com.atguigu.java.ai.langchain4j.rag.DoctorRegistry;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.stream.Collectors;

/**
 * 医生范围解析：确定本轮要查哪些医生，并按 memoryId 保存到 MongoDB。
 * 优先级：当前点名（同姓简称先反问）> 全部/所有/五位 > 继承上一轮 > 这些/这几位 > 反问。
 */
@Service
public class DoctorScopeService {

    // 明确表示全部医生的关键词
    private static final List<String> ALL_KEYWORDS = List.of(
            "全部", "所有", "每位", "每一个", "五位", "五个", "这五位");

    // 有历史范围时上面的继承分支已优先命中，这里只处理「无历史范围但说这些/这几位」，按全部医生兜底
    private static final List<String> THESE_KEYWORDS = List.of("这些", "这几位", "上述");

    @Autowired
    private DoctorRegistry doctorRegistry;

    @Autowired
    private MongoTemplate mongoTemplate;

    /**
     * 解析本轮医生范围；没有范围时返回反问结果，由调用方直接回复。
     */
    public DoctorScopeResult resolve(Long memoryId, String message) {
        // 当前点名了医生，直接覆盖旧范围
        DoctorRegistry.MentionResult mention = doctorRegistry.findMentioned(message);
        if (mention.hasAmbiguousSurname()) {
            // 同姓医生不止一位，先反问具体是哪位，不猜
            return DoctorScopeResult.clarify(buildAmbiguousMessage(mention.ambiguousDoctors()));
        }
        if (!mention.doctors().isEmpty()) {
            // 把匹配到的医生转成 ID 列表，保存为本轮查询范围
            return saveResolvedScope(memoryId, mention.doctors().stream()
                    .map(DoctorRegistry.Doctor::id)
                    .toList());
        }

        // 明确问了全部医生
        if (containsAny(message, ALL_KEYWORDS)) {
            return saveResolvedScope(memoryId, doctorRegistry.allIds());
        }

        // 没点名，沿用上一轮范围
        List<String> savedDoctorIds = getDoctorIds(memoryId);
        if (!savedDoctorIds.isEmpty()) {
            return DoctorScopeResult.resolved(savedDoctorIds);
        }

        // 没有历史范围，但用户说“这些/这几位”
        if (containsAny(message, THESE_KEYWORDS)) {
            return saveResolvedScope(memoryId, doctorRegistry.allIds());
        }

        // 还是确定不了范围，直接反问
        return DoctorScopeResult.clarify(buildClarifyMessage());
    }

    /**
     * 读取当前会话保存的医生范围，供检索器做 doctor_id 过滤。
     */
    public List<String> getDoctorIds(Long memoryId) {
        if (memoryId == null) {
            return List.of();
        }
        DoctorSessionScope scope = mongoTemplate.findOne(
                new Query(Criteria.where("_id").is(memoryId)), DoctorSessionScope.class);
        if (scope == null || scope.getDoctorIds() == null) {
            return List.of();
        }
        return scope.getDoctorIds();
    }

    /**
     * 清理会话范围，和聊天记忆一起在新建会话时删除。
     */
    public void clear(Long memoryId) {
        if (memoryId == null) {
            return;
        }
        mongoTemplate.remove(new Query(Criteria.where("_id").is(memoryId)), DoctorSessionScope.class);
    }

    /**
     * 保存本轮医生范围；同一 memoryId 已存在就覆盖，不存在就新建。
     */
    private DoctorScopeResult saveResolvedScope(Long memoryId, List<String> doctorIds) {
        if (memoryId != null) {
            Update update = new Update().set("doctorIds", doctorIds);
            mongoTemplate.upsert(
                    new Query(Criteria.where("_id").is(memoryId)),
                    update,
                    DoctorSessionScope.class);
        }
        return DoctorScopeResult.resolved(doctorIds);
    }

    /**
     * 判断问题里是否包含指定关键词。
     */
    private boolean containsAny(String message, List<String> keywords) {
        if (message == null || message.isBlank()) {
            return false;
        }
        return keywords.stream().anyMatch(message::contains);
    }

    /**
     * 同姓医生有多位时，列出候选医生让用户确认。
     */
    private String buildAmbiguousMessage(List<DoctorRegistry.Doctor> ambiguousDoctors) {
        String doctors = ambiguousDoctors.stream()
                .map(doctor -> doctor.name() + "（" + doctor.department() + "）")
                .collect(Collectors.joining("、"));
        return "请问您咨询的是哪位医生？" + doctors + "。";
    }

    /**
     * 拼出反问消息，列出可查询的医生和科室。
     */
    private String buildClarifyMessage() {
        String doctors = doctorRegistry.all().stream()
                .map(doctor -> doctor.name() + "（" + doctor.department() + "）")
                .collect(Collectors.joining("、"));
        return "请问您咨询哪位专家？目前可以查询：" + doctors
                + "。也可以直接问“这五位专家的挂号费”。";
    }

    /**
     * 范围解析结果：needClarify=true 时直接反问，不进入检索和模型调用。
     */
    public record DoctorScopeResult(List<String> doctorIds, boolean needClarify, String message) {

        // 解析成功：带上医生 ID，不用反问
        public static DoctorScopeResult resolved(List<String> doctorIds) {
            return new DoctorScopeResult(doctorIds, false, null);
        }

        // 解析不出来：没有医生 ID，标记要反问，反问话术放 message
        public static DoctorScopeResult clarify(String message) {
            return new DoctorScopeResult(List.of(), true, message);
        }
    }
}
