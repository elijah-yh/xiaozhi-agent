package com.atguigu.java.ai.langchain4j.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 医生排班/号源：记录某医生在某科室、某日期、某时段的剩余号数。
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class DoctorSchedule {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String department;
    private String doctorName;
    private String date;
    private String time;
    private Integer remaining;
}
