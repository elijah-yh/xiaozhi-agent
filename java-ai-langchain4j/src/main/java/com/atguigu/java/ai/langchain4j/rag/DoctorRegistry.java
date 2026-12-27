package com.atguigu.java.ai.langchain4j.rag;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 医生登记簿：在代码里固定维护可查询的医生清单，供知识库入库补元数据和对话解析医生范围共用。
 * 新增医生时在这里补一条，同时把对应文档放到 knowledge/doctor 目录并加入默认文档列表。
 */
@Component
public class DoctorRegistry {

    /**
     * 医生档案：id 用于检索过滤，name 用于识别用户问题中的医生，department 用于展示和溯源。
     */
    public record Doctor(String id, String name, String department) {
    }

    // 当前模拟的 5 位专家，专家门诊挂号费统一为 100 元，出诊时间各不相同
    private static final List<Doctor> DOCTORS = List.of(
            new Doctor("D001", "张建国", "神经内科"),
            new Doctor("D002", "王振华", "心内科"),
            new Doctor("D003", "刘志强", "呼吸内科"),
            new Doctor("D004", "陈国栋", "消化内科"),
            new Doctor("D005", "杨海涛", "骨科")
    );

    /**
     * 返回全部医生，用于“这些/全部”范围解析和反问提示语。
     */
    public List<Doctor> all() {
        return DOCTORS;
    }

    /**
     * 返回全部医生 ID，用于“全部/所有”这类范围。
     */
    public List<String> allIds() {
        return DOCTORS.stream().map(Doctor::id).toList();
    }

    /**
     * 找出用户问题里提到的医生，没提到返回空结果。
     * 支持完整姓名和“姓 + 医生/大夫”的简称；同姓医生有多位时只返回歧义结果，不猜具体是哪位。
     */
    public MentionResult findMentioned(String text) {
        if (text == null || text.isBlank()) {
            return new MentionResult(List.of(), List.of());
        }

        Set<Doctor> matched = new LinkedHashSet<>();
        // 先按完整姓名匹配，如“张建国”
        for (Doctor doctor : DOCTORS) {
            if (text.contains(doctor.name())) {
                matched.add(doctor);
            }
        }

        List<Doctor> ambiguous = new ArrayList<>();
        // 再按“姓 + 医生/大夫”匹配简称，如“张医生”
        for (Doctor doctor : DOCTORS) {
            String surname = doctor.name().substring(0, 1);
            if (!text.contains(surname + "医生") && !text.contains(surname + "大夫")) {
                continue;
            }
            List<Doctor> sameSurname = DOCTORS.stream()
                    .filter(item -> item.name().startsWith(surname))
                    .toList();
            if (sameSurname.size() > 1) {
                for (Doctor item : sameSurname) {
                    if (!ambiguous.contains(item)) {
                        ambiguous.add(item);
                    }
                }
            } else {
                matched.add(doctor);
            }
        }
        return new MentionResult(List.copyOf(matched), List.copyOf(ambiguous));
    }

    /**
     * 医生提及结果：doctors 是明确提到的医生，ambiguousDoctors 是只说了同姓简称、需要反问确认的候选医生。
     */
    public record MentionResult(List<Doctor> doctors, List<Doctor> ambiguousDoctors) {

        public boolean hasAmbiguousSurname() {
            return !ambiguousDoctors.isEmpty();
        }
    }

    /**
     * 按医生姓名精确查找，用于入库时补齐医生档案的元数据。
     * 返回 null 表示该文件名不在医生登记簿中，按普通文档处理。
     */
    public Doctor findByName(String name) {
        return DOCTORS.stream()
                .filter(doctor -> doctor.name().equals(name))
                .findFirst()
                .orElse(null);
    }
}
